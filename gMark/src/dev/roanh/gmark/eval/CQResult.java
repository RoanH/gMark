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

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import dev.roanh.gmark.lang.cq.VarCQ;

/**
 * Distinct projected tuples of vertex IDs. A true Boolean query has one
 * empty tuple, while a false one has no tuples.
 * @author Dazai
 */
public final class CQResult{
	/** The ordered columns. */
	private final List<VarCQ> freeVariables;
	/** The distinct rows. */
	private final Set<List<Integer>> tuples;

	/**
	 * Copies the projected answer.
	 * @param freeVariables The ordered columns.
	 * @param tuples The matching rows.
	 */
	CQResult(List<VarCQ> freeVariables, Stream<List<Integer>> tuples){
		this.freeVariables = List.copyOf(freeVariables);
		this.tuples = tuples.map(List::copyOf).collect(Collectors.toUnmodifiableSet());
	}

	/**
	 * Gets the projected query head.
	 * @return The variables in tuple order.
	 */
	public List<VarCQ> getFreeVariables(){
		return freeVariables;
	}

	/**
	 * Gets the matching assignments to the free variables.
	 * @return The immutable set of distinct tuples.
	 */
	public Set<List<Integer>> getTuples(){
		return tuples;
	}

	/**
	 * Gets the result cardinality.
	 * @return The number of distinct tuples.
	 */
	public int size(){
		return tuples.size();
	}

	/**
	 * Tests whether the answer is empty.
	 * @return True if there are no matches.
	 */
	public boolean isEmpty(){
		return tuples.isEmpty();
	}

	/**
	 * Tests the truth of a Boolean query or existence of any result row.
	 * @return True if the query has a witness.
	 */
	public boolean matches(){
		return !isEmpty();
	}
}
