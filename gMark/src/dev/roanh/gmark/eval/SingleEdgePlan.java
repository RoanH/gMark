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
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import dev.roanh.gmark.ast.QueryTree;
import dev.roanh.gmark.lang.cpq.CPQ;
import dev.roanh.gmark.lang.cq.AtomCQ;
import dev.roanh.gmark.lang.cq.CQ;
import dev.roanh.gmark.lang.cq.VarCQ;

/**
 * A CQ plan with one path query per atom, in query order.
 * @param head The projected variables in formal syntax order.
 * @param steps The path queries to join.
 * @author Dazai
 */
record SingleEdgePlan(List<VarCQ> head, List<Step> steps){
	/**
	 * Copies the projection and steps to preserve their order.
	 */
	SingleEdgePlan{
		head = List.copyOf(head);
		steps = List.copyOf(steps);
	}

	/**
	 * Builds a plan in which equal endpoints only match self-loops.
	 * @param query The query to plan.
	 * @return The single-edge plan.
	 */
	static SingleEdgePlan of(CQ query){
		List<VarCQ> head = query.getFreeVariables().stream().sorted(Comparator.comparing(VarCQ::getName)).toList();
		Set<VarCQ> isolated = new HashSet<>(head);
		isolated.addAll(query.getBoundVariables());

		List<Step> steps = new ArrayList<>();
		QueryTree body = query.toAbstractSyntaxTree();
		for(int i = 0; i < body.getArity(); i++){
			AtomCQ atom = (AtomCQ)body.getOperand(i).getEdgeAtom();
			VarCQ source = atom.getSource();
			VarCQ target = atom.getTarget();
			isolated.remove(source);
			isolated.remove(target);
			CPQ edge = CPQ.label(atom.getLabel());
			steps.add(new Step(source, target, source.equals(target) ? CPQ.intersect(edge, CPQ.id()) : edge));
		}

		//A variable outside the body can take any vertex as its value.
		for(VarCQ variable : isolated){
			steps.add(new Step(variable, variable, CPQ.id()));
		}
		return new SingleEdgePlan(head, steps);
	}

	/**
	 * A path query and the variables bound by its result pairs.
	 */
	record Step(VarCQ source, VarCQ target, CPQ path){
	}
}
