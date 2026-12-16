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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import dev.roanh.gmark.data.SourceTargetPair;
import dev.roanh.gmark.lang.cpq.CPQ;
import dev.roanh.gmark.lang.cq.CQ;
import dev.roanh.gmark.lang.cq.VarCQ;
import dev.roanh.gmark.type.schema.Predicate;
import dev.roanh.gmark.util.graph.generic.IntGraph;

public class CQEvaluatorTest{
	private static final Predicate first = new Predicate(0, "a");
	private static final Predicate second = new Predicate(1, "b");

	@Test
	public void exhaustive(){
		//Each bit selects one possible labelled edge on two vertices.
		for(int mask = 0; mask < 256; mask++){
			IntGraph graph = new IntGraph(2, 2);
			for(int bit = 0; bit < 8; bit++){
				if((mask & (1 << bit)) != 0){
					graph.addEdge(bit & 1, (bit >> 1) & 1, bit >> 2);
				}
			}
			checkShapes(graph);
		}
		checkShapes(example());
	}

	private void checkShapes(IntGraph graph){
		CQEvaluator evaluator = new CQEvaluator(new DatabaseGraph(graph));
		//Each pair names the source and target variables. Labels alternate between a and b.
		for(String shape : List.of(
			"01 12 23", "01 02 03", "01 02 13 14", "01 02 13 23",
			"01 12 20", "01 12 23 30", "01 12 23 34 40", "01 12 23 30 24 34",
			"01 02 03 12 13 23", "00", "00 01 11", "01 01", "01 23", "01 12 34"
		)){
			String[] edges = shape.split(" ");
			int variables = shape.chars().max().orElseThrow() - '0' + 1;
			for(int arity = 0; arity <= Math.min(4, variables); arity++){
				CQ query = CQ.empty();
				List<VarCQ> columns = new ArrayList<>();
				for(int index = 0; index < variables; index++){
					String name = String.valueOf(index);
					columns.add(index < arity ? query.addFreeVariable(name) : query.addBoundVariable(name));
				}
				for(int index = 0; index < edges.length; index++){
					String edge = edges[index];
					query.addAtom(columns.get(edge.charAt(0) - '0'), index % 2 == 0 ? first : second, columns.get(edge.charAt(1) - '0'));
				}
				Set<List<Integer>> expected = new HashSet<>();
				enumerate(graph, edges, new int[variables], 0, arity, expected);
				CQResult result = evaluator.evaluate(query);
				assertEquals(columns.subList(0, arity), result.getFreeVariables());
				assertEquals(expected, result.getTuples(), query::toString);
			}
		}
	}

	//Try every variable assignment and check all atoms directly on the input graph.
	private void enumerate(IntGraph graph, String[] edges, int[] values, int depth, int arity, Set<List<Integer>> expected){
		if(depth < values.length){
			for(int vertex = 0; vertex < graph.getVertexCount(); vertex++){
				values[depth] = vertex;
				enumerate(graph, edges, values, depth + 1, arity, expected);
			}
			return;
		}
		for(int index = 0; index < edges.length; index++){
			String edge = edges[index];
			if(!graph.hasEdge(values[edge.charAt(0) - '0'], values[edge.charAt(1) - '0'], index % 2)){
				return;
			}
		}
		List<Integer> tuple = new ArrayList<>();
		for(int index = 0; index < arity; index++){
			tuple.add(values[index]);
		}
		expected.add(tuple);
	}

	@Test
	public void reachability(){
		DatabaseGraph graph = new DatabaseGraph(example());
		ReachabilityQueryEvaluator reachability = new ReachabilityQueryEvaluator(graph);
		CQEvaluator evaluator = new CQEvaluator(graph);
		for(CPQ cpq : List.of(
			CPQ.label(first), CPQ.labels(first, second), CPQ.label(second.getInverse()),
			CPQ.labels(first.getInverse(), second, first), CPQ.intersect(first, second),
			CPQ.intersect(CPQ.labels(first, second), CPQ.label(first.getInverse())),
			CPQ.intersect(CPQ.id(), CPQ.label(first)), CPQ.id()
		)){
			CQResult result = evaluator.evaluate(cpq.toCQ());
			Set<SourceTargetPair> actual = new HashSet<>();
			for(List<Integer> tuple : result.getTuples()){
				actual.add(new SourceTargetPair(tuple.getFirst(), tuple.getLast()));
			}
			assertEquals(Set.copyOf(reachability.evaluate(PathQuery.of(cpq)).getSourceTargetPairs()), actual, cpq::toString);
		}
	}

	@Test
	public void singleEdgePlan(){
		CQ query = CQ.parse("(z, a) ← a(z, x), b(x, x)", List.of(first, second));
		VarCQ z = query.getVariable("z");
		VarCQ x = query.getVariable("x");
		VarCQ a = query.getVariable("a");
		SingleEdgePlan plan = SingleEdgePlan.of(query);
		assertEquals(List.of(a, z), plan.head());
		assertEquals(3, plan.steps().size());
		ReachabilityQueryEvaluator evaluator = new ReachabilityQueryEvaluator(example());
		SingleEdgePlan.Step edge = plan.steps().getFirst();
		assertEquals(z, edge.source());
		assertEquals(x, edge.target());
		assertEquals(4, evaluator.evaluate(PathQuery.of(edge.path())).getEdgeCount());
		SingleEdgePlan.Step loop = plan.steps().get(1);
		assertEquals(x, loop.source());
		assertEquals(x, loop.target());
		assertEquals(0, evaluator.evaluate(PathQuery.of(loop.path())).getEdgeCount());
		SingleEdgePlan.Step isolated = plan.steps().getLast();
		assertEquals(a, isolated.source());
		assertEquals(a, isolated.target());
		assertEquals(4, evaluator.evaluate(PathQuery.of(isolated.path())).getEdgeCount());
	}

	@Test
	public void projection(){
		CQEvaluator evaluator = new CQEvaluator(new DatabaseGraph(example()));
		CQ query = CQ.parse("(z, a) ← a(z, x), a(z, x), b(x, a)", List.of(first, second));
		CQResult result = evaluator.evaluate(query);
		assertEquals(List.of(query.getVariable("a"), query.getVariable("z")), result.getFreeVariables());
		assertEquals(Set.of(List.of(1, 0), List.of(2, 0), List.of(3, 0), List.of(1, 2)), result.getTuples());
		assertEquals(4, evaluator.count(query));
		assertThrows(UnsupportedOperationException.class, ()->result.getFreeVariables().clear());
		assertThrows(UnsupportedOperationException.class, ()->result.getTuples().clear());
		assertThrows(UnsupportedOperationException.class, ()->result.getTuples().iterator().next().clear());
	}

	@Test
	public void emptyBody(){
		CQEvaluator evaluator = new CQEvaluator(new DatabaseGraph(new IntGraph(2, 2)));
		CQ query = CQ.empty();
		assertEquals(Set.of(List.of()), evaluator.evaluate(query).getTuples());
		VarCQ source = query.addFreeVariable("x");
		assertEquals(Set.of(List.of(0), List.of(1)), evaluator.evaluate(query).getTuples());
		query.addAtom(source, first, query.addBoundVariable("y"));
		CQResult result = evaluator.evaluate(query);
		assertFalse(result.matches());
		assertTrue(result.isEmpty());
	}

	private IntGraph example(){
		IntGraph graph = new IntGraph(4, 2);
		graph.addEdge(0, 0, 0);
		graph.addEdge(0, 1, 0);
		graph.addEdge(0, 2, 0);
		graph.addEdge(0, 1, 1);
		graph.addEdge(1, 2, 1);
		graph.addEdge(2, 0, 0);
		graph.addEdge(2, 3, 1);
		return graph;
	}
}
