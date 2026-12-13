package dev.roanh.gmark.index.bisim;

import java.util.List;
import java.util.stream.Collectors;

import dev.roanh.cpqindex.LabelledPath;

public class BisimBlockFull extends BisimBlock{
	/**
	 * Blocks from previous layers that were combined to form this layer.
	 */
	private final List<BlockPair> combinations;
	/**
	 * The block from the previous layer that the paths in this block were stored at.
	 * Potentially null if there is no ancestor block because this block newly formed.
	 * @see #getPaths()
	 */
	private final BisimBlock ancestor;
	
	/**
	 * Constructs a new index block for the given diameter and with the given paths.
	 * @param k The diameter this block is for, corresponds to the index layer.
	 * @param slice The paths to store at this block.
	 */
	protected BisimBlockFull(int k, List<LabelledPath> slice){
		super(k, slice);
		
		LabelledPath range = slice.get(0);
		combinations = range.getSegments().stream().map(BlockPair::new).collect(Collectors.toList());
		ancestor = range.hasAncestor() ? range.getAncestor().getBlock() : null;
	}
	
	public BisimBlock getAncestor(){
		return ancestor;
	}
	
	public boolean hasAncestor(){
		return ancestor != null;
	}
	
	public List<BlockPair> getCombinations(){
		return combinations;
	}
	
	/**
	 * Checks if this block is new at its layer, meaning it is not a
	 * refinement of a block on a previous index layer. New blocks capture
	 * connections between vertices that were not connected at lower values of k.
	 * @return True if this a new block instead of a refined block.
	 */
	public boolean isNewBlock(){
		return combinations.isEmpty();
	}
	
//	/**
//	 * Reads a previously saved block from the given input stream.
//	 * @param in The stream to read from.
//	 * @param full True if extra information has to be read.
//	 * @param blockMap A map of already read blocks indexed by ID.
//	 * @throws IOException When an IOException occurs.
//	 */
//	private BisimBlock(DataInputStream in, boolean full, RangeList<Block> blockMap) throws IOException{
//		id = in.readInt();
//
//		int len = in.readInt();
//		paths = new ArrayList<Pair>(len);
//		for(int i = 0; i < len; i++){
//			paths.add(new Pair(in));
//		}
//
//		if(full){
//			k = in.readInt();
//
//			len = in.readInt();
//			labels = new ArrayList<LabelSequence>(len);
//			for(int i = 0; i < len; i++){
//				labels.add(new LabelSequence(in, predicates));
//			}
//
//			int anc = in.readInt();
//			ancestor = anc == -1 ? null : blockMap.get(anc);
//
//			len = in.readInt();
//			combinations = new ArrayList<BlockPair>(len);
//			for(int i = 0; i < len; i++){
//				combinations.add(new BlockPair(in, blockMap));
//			}
//		}else{
//			k = -1;
//			ancestor = null;
//			labels = null;
//			combinations = null;
//		}
//	}
	
//	/**
//	 * Writes this block to the given stream.
//	 * @param out The stream to write to.
//	 * @param full True to write extended information required
//	 *        to later compute cores.
//	 * @throws IOException When an IOException occurs.
//	 */
//	private final void write(DataOutputStream out, boolean full) throws IOException{
//		out.writeInt(id);
//
//		out.writeInt(paths.size());
//		for(Pair pair : paths){
//			pair.write(out);
//		}
//
//		if(full){
//			out.writeInt(k);
//
//			out.writeInt(labels == null ? 0 : labels.size());
//			if(labels != null){
//				for(LabelSequence seq : labels){
//					seq.write(out);
//				}
//			}
//
//			out.writeInt(ancestor == null ? -1 : ancestor.getId());
//
//			out.writeInt(combinations == null ? 0 : combinations.size());
//			if(combinations != null){
//				for(BlockPair pair : combinations){
//					pair.write(out);
//				}
//			}
//		}
//	}
}
