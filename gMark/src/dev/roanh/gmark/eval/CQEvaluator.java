/*
 * gMark: A domain- and query language-independent query workload generator and query language utility library.
 * Copyright (C) 2021  Roan Hofland (roan@roanh.dev).  All rights reserved.
 * GitHub Repository: https://github.com/RoanH/gMark
 *
 * gMark is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * gMark is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package dev.roanh.gmark.eval;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import dev.roanh.gmark.ast.QueryTree;
import dev.roanh.gmark.data.SourceTargetPair;
import dev.roanh.gmark.lang.cq.AtomCQ;
import dev.roanh.gmark.lang.cq.CQ;
import dev.roanh.gmark.lang.cq.VarCQ;

/**
 * Evaluates conjunctive queries by joining matching edges in query order.
 * @author Dazai
 */
public class CQEvaluator{
	/**
	 * The graph to query.
	 */
	private final DatabaseGraph graph;

	/**
	 * Constructs a conjunctive query evaluator.
	 * @param graph The database graph.
	 */
	public CQEvaluator(DatabaseGraph graph){
		this.graph = Objects.requireNonNull(graph);
	}

	/**
	 * Evaluates a CQ with distinct results. Columns follow the variable
	 * name order used by {@link CQ#toFormalSyntax()}.
	 * @param query The query to evaluate.
	 * @return The distinct assignments to the free variables.
	 */
	public CQResult evaluate(CQ query){
		List<VarCQ> head = query.getFreeVariables().stream().sorted(Comparator.comparing(VarCQ::getName)).toList();
		Set<VarCQ> isolated = new HashSet<>(head);
		isolated.addAll(query.getBoundVariables());

		List<Map<VarCQ, Integer>> rows = List.of(Map.of());
		QueryTree body = query.toAbstractSyntaxTree();
		for(int i = 0; i < body.getArity() && !rows.isEmpty(); i++){
			AtomCQ atom = (AtomCQ)body.getOperand(i).getEdgeAtom();
			isolated.remove(atom.getSource());
			isolated.remove(atom.getTarget());
			rows = join(rows, atom.getSource(), atom.getTarget(), graph.selectLabel(atom.getLabel()));
		}

		//A variable outside the body can take any vertex as its value.
		for(VarCQ variable : isolated){
			if(rows.isEmpty()){
				break;
			}
			rows = join(rows, variable, variable, graph.selectIdentity());
		}
		return new CQResult(head, rows.stream().map(row->head.stream().map(row::get).toList()));
	}

	/**
	 * Extends each assignment with the edges that agree on shared variables.
	 * @param rows The assignments for the previous atoms.
	 * @param source The source variable.
	 * @param target The target variable.
	 * @param relation The candidate edges.
	 * @return The extended assignments.
	 */
	private List<Map<VarCQ, Integer>> join(List<Map<VarCQ, Integer>> rows, VarCQ source, VarCQ target, ResultGraph relation){
		List<Map<VarCQ, Integer>> result = new ArrayList<>();
		List<SourceTargetPair> edges = relation.getSourceTargetPairs();
		for(Map<VarCQ, Integer> row : rows){
			for(SourceTargetPair edge : edges){
				if(row.getOrDefault(source, edge.source()) != edge.source() || row.getOrDefault(target, edge.target()) != edge.target()){
					continue;
				}
				if(source.equals(target) && edge.source() != edge.target()){
					continue;
				}
				Map<VarCQ, Integer> match = new HashMap<>(row);
				match.put(source, edge.source());
				match.put(target, edge.target());
				result.add(match);
			}
		}
		return result;
	}

	/**
	 * Counts distinct projected tuples by materialising the answer.
	 * @param query The query to evaluate.
	 * @return The number of tuples.
	 */
	public long count(CQ query){
		return evaluate(query).size();
	}
}
