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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import dev.roanh.gmark.data.SourceTargetPair;
import dev.roanh.gmark.lang.cq.CQ;
import dev.roanh.gmark.lang.cq.VarCQ;

/**
 * Evaluates conjunctive queries by joining matching edges in query order.
 * @author Dazai
 */
public class CQEvaluator{
	/**
	 * Evaluates the path query for each plan step.
	 */
	private final ReachabilityQueryEvaluator evaluator;

	/**
	 * Constructs a conjunctive query evaluator.
	 * @param graph The database graph.
	 */
	public CQEvaluator(DatabaseGraph graph){
		evaluator = new ReachabilityQueryEvaluator(Objects.requireNonNull(graph));
	}

	/**
	 * Evaluates a CQ with distinct results. Columns follow the variable
	 * name order used by {@link CQ#toFormalSyntax()}.
	 * @param query The query to evaluate.
	 * @return The distinct assignments to the free variables.
	 */
	public CQResult evaluate(CQ query){
		SingleEdgePlan plan = SingleEdgePlan.of(query);
		List<Map<VarCQ, Integer>> rows = List.of(Map.of());
		for(SingleEdgePlan.Step step : plan.steps()){
			ResultGraph relation = evaluator.evaluate(PathQuery.of(step.path()));
			rows = join(rows, step.source(), step.target(), relation);
			if(rows.isEmpty()){
				break;
			}
		}
		List<VarCQ> head = plan.head();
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
