package dev.roanh.gmark.index.cpqnative;

import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.ListIterator;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;

import dev.roanh.cpqindex.CanonForm;
import dev.roanh.cpqindex.Index;
import dev.roanh.cpqindex.Index.Block;
import dev.roanh.cpqindex.LabelSequence;
import dev.roanh.cpqindex.ProgressListener;
import dev.roanh.gmark.index.bisim.BisimBlockFull;
import dev.roanh.gmark.index.bisim.BisimIndexCalculator;
import dev.roanh.gmark.index.bisim.BisimIndexFull;
import dev.roanh.gmark.index.bisim.BlockPair;
import dev.roanh.gmark.lang.cpq.CPQ;
import dev.roanh.gmark.lang.cpq.QueryGraphCPQ;
import dev.roanh.gmark.type.schema.Predicate;
import dev.roanh.gmark.util.graph.generic.UniqueGraph;
import dev.roanh.nauty.api.NautyApi;

public class CPQNativeIndexCalculator{
	private final BisimIndexCalculator bisimCalculator = new BisimIndexCalculator();

	private CPQNativeProgressListener progress = CPQNativeProgressListener.NONE;
	private int k;
	private int maxIntersections = Integer.MAX_VALUE;
	private int threads = Runtime.getRuntime().availableProcessors();

	public void setK(int k){
		bisimCalculator.setK(k);
		this.k = k;
	}
	
	public void setThreads(int threads){
		this.threads = threads;
	}
	
	public void setSorted(boolean sorted){
		bisimCalculator.setSorted(sorted);
	}
	
	public void setMaxIntersections(int maxIntersections){
		this.maxIntersections = maxIntersections;
	}
	
	public void setProgressListener(CPQNativeProgressListener listener){
		bisimCalculator.setProgressListener(listener);
		progress = listener;
	}
	
	
	
	
	
	
	
	public CPQNativeIndex compute(UniqueGraph<Integer, Predicate> g) throws IllegalArgumentException{
		return compute(bisimCalculator.computeFull(g));
	}
	
	public CPQNativeIndex compute(BisimIndexFull base) throws IllegalArgumentException{
		if(k != base.getK()){
			throw new IllegalArgumentException("Base index k differs from the requested diameter.");
		}
		
		
		//TODO
		return null;
		
	}
	
	/**
	 * Computes CPQ cores for each block in this index. Note that if this index
	 * was saved and read back that it is only possible to compute cores if the
	 * index was fully saved with extra state information.
	 * @param threads The number of CPU threads to use to compute cores.
	 * @throws InterruptedException When the current thread is interrupted.
	 * @throws IllegalStateException When cores have already been computed for
	 *         this index of when this index is read back and was not fully saved.
	 * @see #setIntersections(int)
	 * @see #setProgressListener(ProgressListener)
	 * @see #write(OutputStream, boolean)
	 * @see #Index(InputStream)
	 */
	private final void computeCores(BisimIndexFull base) throws InterruptedException, IllegalStateException{
		if(computeCores){
			throw new IllegalStateException("Cores have already been computed.");
		}else if(predicates == null){
			throw new IllegalStateException("Cannot compute cores on an index that wasn't fully saved.");
		}
		
		ExecutorService executor = Executors.newFixedThreadPool(threads, NautyThread::new);

		//process cores layer by layer
		for(int i = 0; i < k; i++){
			progress.coresStart(i + 1);
			
			final int total = layers.get(i).size();
			Lock lock = new ReentrantLock();
			Condition cond = lock.newCondition();
			AtomicInteger done = new AtomicInteger(0);
			ListIterator<Block> iter = layers.get(i).listIterator(total);
			while(iter.hasPrevious()){
				Block block = iter.previous();
				executor.execute(()->{
					try{
						((NautyThread)Thread.currentThread()).computeCores(block);

						if(done.incrementAndGet() == total){
							lock.lock();
						}else if(!lock.tryLock()){
							return;
						}

						try{
							cond.signal();
						}finally{
							lock.unlock();
						}
					}catch(Throwable t){
						System.err.println("FATAL");
						t.printStackTrace();
						progress.intermediateProgress(-1, -1, -1);
					}
				});
			}
			
			long lastUpdate = 0;
			while(true){
				try{
					lock.lock();
					if(cond.await(10, TimeUnit.MINUTES)){
						int val = done.get();
						progress.coresBlocksDone(val, total);
						if(val == total){
							break;
						}
					}

					if(lastUpdate < System.currentTimeMillis() - TimeUnit.MINUTES.toMillis(10)){
						progress.intermediateProgress(blocks.stream().mapToInt(b->b.canonCores.size()).summaryStatistics().getSum(), done.get(), total);
						lastUpdate = System.currentTimeMillis();
					}
				}finally{
					lock.unlock();
				}
			}
			
			progress.coresEnd(i + 1);
		}
		
		executor.shutdown();
		computeCores = true;
		mapCoresToBlocks();
	}
	
	
	
	
	
	
	
	
	
	
	
	
	
	
	private static record BlockData()
	
	private final class NautyThread extends Thread{
		private final NautyApi nauty = new NautyApi();
		
		private NautyThread(Runnable task){
			super(task);
		}
		
		/**
		 * Computes all the CPQ cores for this block.
		 * @param nauty The nauty instance to use for canonical labelling.
		 * @throws InterruptedException When the current thread is interrupted.
		 */
		private final void computeCores(BisimBlockFull block) throws InterruptedException{
			//inherited from previous layer blocks
			if(ancestor != null){//only need to go back one level since the previous level already collected the level before that
				//these are by definition of a different diameter
				canonCores.addAll(ancestor.canonCores);
				cores.addAll(ancestor.cores);
			}
			
			//all cores so far are inherited fully processed cores from the ancestor, we skip these for intersection with each other and identity
			final int skip = cores.size();
			boolean noSave = k == Index.this.k && !computeLabels;
			
			if(combinations.isEmpty()){
				//for layer 1 the cores are the label sequences (which are distinct cores)
				for(LabelSequence seq : labels){
					addCore(CanonForm.computeCanon(nauty, CPQ.labels(seq.getLabels()), true), false);
				}
			}else{
				//all combinations of cores from previous layers (this can generate duplicates, but all are cores unless both cores are a loop)
				for(BlockPair pair : combinations){
					for(CPQ core1 : pair.first().cores){
						for(CPQ core2 : pair.second().cores){
							addCore(nauty, CPQ.concat(core1, core2), false);
						}
					}
				}
			}
			
			//all cores up to intersection
			final int end = cores.size();
			
			//all intersections of cores (these are all distinct cores unless blackflow happens, so we cannot assume them to be cores)
			if(maxIntersections >= 2){
				QueryGraphCPQ[] graphs = new QueryGraphCPQ[cores.size()];
				for(int i = 0; i < graphs.length; i++){
					graphs[i] = cores.get(i).toQueryGraph();
				}

				final int max = cores.size();
				BitSet[] conflicts = new BitSet[max];
				conflicts[0] = new BitSet(0);
				for(int i = 1; i < max; i++){
					QueryGraphCPQ a = graphs[i];
					conflicts[i] = new BitSet(i);
					for(int j = skip; j < i; j++){
						//if CPQs are homomorphic they collapse on intersection
						QueryGraphCPQ b = graphs[j];
						if(a.isHomomorphicTo(b) || b.isHomomorphicTo(a)){
							conflicts[i].set(j);
						}
					}
				}
			
				List<CanonForm> held = new ArrayList<CanonForm>();
				for(int i = skip; i < max; i++){
					for(int j = 0; j < i; j++){
						if(!conflicts[i].get(j)){
							//this really only applies for k > 2, but any decrease in options is welcome
							CPQ q = CPQ.intersect(cores.get(i), cores.get(j));
							CanonForm canon = CanonForm.computeCanon(nauty, q, false);
							held.add(canon);
							if(canon.wasCore()){
								if(isLoop()){
									held.add(CanonForm.computeCanon(nauty, CPQ.intersect(q, CPQ.id()), false));
								}
							}else{
								conflicts[i].set(j);
							}
						}
					}
				}
				
				if(maxIntersections >= 3){
					computeIntersectionCores(nauty, cores, 0, skip, max, new ArrayList<CPQ>(), new BitSet(cores.size()), conflicts, noSave, isLoop());
				}
				
				for(CanonForm form : held){
					addCore(form, noSave);
				}
			}
			
			//intersect with identity if possible, these are not always cores and not always unique (note that intersections were already handled so they are skipped)
			if(isLoop()){
				for(int i = skip; i < end; i++){
					addCore(nauty, CPQ.intersect(cores.get(i), CPQ.id()), noSave);
				}
			}
			
			if(noSave){
				cores = null;
			}
		}
		
		/**
		 * Computes intersection derived CPQ for this index. All sub sets of the given
		 * list of CPQs need to be intersected and added as a potential core.
		 * @param nauty The nauty instance to use for canonical labelling.
		 * @param items The list of CPQs to intersect all sub sets of.
		 * @param offset The current CPQ in the list of CPQs to pick of skip for the
		 *        subset currently being constructed.
		 * @param restricted End of restricted range of CPQs. At most one CPQ from the range
		 *        {@code 0...restricted} is allowed to to be included in an intersection as
		 *        this range includes already computed intersections from a previous layer.
		 * @param max The maximum index in the list of items to pick, higher indices are not considered.
		 * @param set The set of CPQs picked for the current subset.
		 * @param selected Bit set indicating by index which CPQs are picked for the current subset.
		 * @param conflicts Bit set array indicating which CPQs are subsets of each other and thus would
		 *        never be a core if intersected.
		 * @param noSave Whether explicit cores should be saved to {@link #cores}.
		 * @param id True if this block is a loop so all computed cores also need to be intersected with identity.
		 * @throws IllegalArgumentException When the current thread is interrupted.
		 * @throws InterruptedException When the current thread is interrupted.
		 */
		private final void computeIntersectionCores(NautyApi nauty, List<CPQ> items, int offset, final int restricted, final int max, List<CPQ> set, BitSet selected, BitSet[] conflicts, final boolean noSave, final boolean id) throws IllegalArgumentException, InterruptedException{
			if(offset >= max || set.size() == maxIntersections){
				if(set.size() >= 3){
					CPQ q = CPQ.intersect(new ArrayList<CPQ>(set));
					CanonForm canon = CanonForm.computeCanon(nauty, q, false);
					addCore(canon, noSave);
					if(id && canon.wasCore()){
						addCore(nauty, CPQ.intersect(q, CPQ.id()), noSave);
					}
				}
			}else{
				//don't pick the element
				computeIntersectionCores(nauty, items, offset + 1, restricted, max, set, selected, conflicts, noSave, id);
				
				//pick the element
				if(conflicts[offset].intersects(selected)){
					//can't pick a conflicting item
					return;
				}
				
				selected.set(offset);
				CPQ q = items.get(offset);
				set.add(q);
				computeIntersectionCores(nauty, items, offset < restricted ? restricted : (offset + 1), restricted, max, set, selected, conflicts, noSave, id);
				set.remove(set.size() - 1);
				selected.clear(offset);
			}
		}
		
		
		
		
		
		
		
		
		
		
		
		
		
		
		
		
		
		
	}
	
	
}
