package gabriel.dgm.village.estate;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.block.BedBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.DoorBlock;
import net.minecraft.block.LanternBlock;
import net.minecraft.block.PaneBlock;
import net.minecraft.block.SlabBlock;
import net.minecraft.block.StairsBlock;
import net.minecraft.block.WallTorchBlock;
import net.minecraft.block.enums.BedPart;
import net.minecraft.block.enums.DoorHinge;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.block.enums.SlabType;
import net.minecraft.util.BlockRotation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

/**
 * The houses the mod builds on a bought plot (phase 35c), made in code: one design per social class, in the
 * timber-frame style of the village, with a gable roof, windows, a door at the front and beds along the back wall.
 * Local coordinates: x across the front, z towards the back, y = 0 the floor (it replaces the ground block); the door
 * looks north (−z) before rotating.
 */
public final class HouseDesigns {
	/** A built house: what to place (air first), where its door is and where the bed heads are, all local. */
	public record Design(int width, int depth, Map<BlockPos, BlockState> blocks, BlockPos door, List<BlockPos> beds) {
	}

	private record Style(int w, int d, int wallH, Block floor, Block base, Block wall, Block corner, Block stairs, Block slab,
			Block door, Block bed, int[] bedXs, boolean stoneBase) {
	}

	private HouseDesigns() {
	}

	private static Style style(String tier) {
		return switch (tier) {
			case "MIDDLE" -> new Style(9, 7, 4, Blocks.SPRUCE_PLANKS, Blocks.COBBLESTONE, Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_LOG,
				Blocks.SPRUCE_STAIRS, Blocks.SPRUCE_SLAB, Blocks.SPRUCE_DOOR, Blocks.BLUE_BED, new int[] {1, 3, 7}, true);
			case "HIGH" -> new Style(11, 9, 5, Blocks.DARK_OAK_PLANKS, Blocks.STONE_BRICKS, Blocks.WHITE_TERRACOTTA, Blocks.DARK_OAK_LOG,
				Blocks.DARK_OAK_STAIRS, Blocks.DARK_OAK_SLAB, Blocks.DARK_OAK_DOOR, Blocks.PURPLE_BED, new int[] {1, 3, 7, 9}, true);
			default -> new Style(7, 7, 3, Blocks.OAK_PLANKS, Blocks.COBBLESTONE, Blocks.OAK_PLANKS, Blocks.OAK_LOG,
				Blocks.OAK_STAIRS, Blocks.OAK_SLAB, Blocks.OAK_DOOR, Blocks.RED_BED, new int[] {1, 5}, false);
		};
	}

	/** Size of the house without the roof overhang: [width, depth]. */
	public static int[] size(String tier) {
		Style s = style(tier);
		return new int[] {s.w(), s.d()};
	}

	public static Design build(String tier) {
		Style s = style(tier);
		int w = s.w(), d = s.d(), h = s.wallH();
		Map<BlockPos, BlockState> b = new LinkedHashMap<>();
		int roofTop = h + 1 + (w + 1) / 2 + 1;
		// Clear the space first (overhang included).
		for (int y = 1; y <= roofTop; y++) {
			for (int x = -1; x <= w; x++) {
				for (int z = -1; z <= d; z++) {
					b.put(new BlockPos(x, y, z), Blocks.AIR.getDefaultState());
				}
			}
		}
		// Floor
		for (int x = 0; x < w; x++) {
			for (int z = 0; z < d; z++) {
				b.put(new BlockPos(x, 0, z), s.floor().getDefaultState());
			}
		}
		// Walls with log corners and a stone base row for the richer houses
		for (int y = 1; y <= h; y++) {
			for (int x = 0; x < w; x++) {
				for (int z = 0; z < d; z++) {
					boolean edgeX = x == 0 || x == w - 1;
					boolean edgeZ = z == 0 || z == d - 1;
					if (!edgeX && !edgeZ) {
						continue;
					}
					Block block = edgeX && edgeZ ? s.corner() : (s.stoneBase() && y == 1) ? s.base() : s.wall();
					b.put(new BlockPos(x, y, z), block.getDefaultState());
				}
			}
		}
		// Top beam of logs around the house
		for (int x = 0; x < w; x++) {
			b.put(new BlockPos(x, h, 0), s.corner().getDefaultState());
			b.put(new BlockPos(x, h, d - 1), s.corner().getDefaultState());
		}
		// Door (looks north, opens inwards)
		int dx = w / 2;
		BlockState door = s.door().getDefaultState().with(DoorBlock.FACING, Direction.SOUTH).with(DoorBlock.HINGE, DoorHinge.LEFT);
		b.put(new BlockPos(dx, 1, 0), door.with(DoorBlock.HALF, DoubleBlockHalf.LOWER));
		b.put(new BlockPos(dx, 2, 0), door.with(DoorBlock.HALF, DoubleBlockHalf.UPPER));
		// Windows
		BlockState paneNS = Blocks.GLASS_PANE.getDefaultState().with(PaneBlock.NORTH, true).with(PaneBlock.SOUTH, true);
		BlockState paneEW = Blocks.GLASS_PANE.getDefaultState().with(PaneBlock.EAST, true).with(PaneBlock.WEST, true);
		for (int z = 2; z < d - 2; z += 2) {
			b.put(new BlockPos(0, 2, z), paneNS);
			b.put(new BlockPos(w - 1, 2, z), paneNS);
		}
		b.put(new BlockPos(dx, 2, d - 1), paneEW);
		if (w >= 9) {
			b.put(new BlockPos(2, 2, 0), paneEW);
			b.put(new BlockPos(w - 3, 2, 0), paneEW);
		}
		// Light: torches along the side walls
		for (int z = w >= 11 ? 2 : d / 2; z <= d - 3; z += 4) {
			b.put(new BlockPos(1, 3, z), Blocks.WALL_TORCH.getDefaultState().with(WallTorchBlock.FACING, Direction.EAST));
			b.put(new BlockPos(w - 2, 3, z), Blocks.WALL_TORCH.getDefaultState().with(WallTorchBlock.FACING, Direction.WEST));
		}
		// Gable roof, ridge from front to back, 1 block of overhang
		int y = h + 1;
		int left = -1, right = w;
		while (right - left >= 2) {
			for (int z = -1; z <= d; z++) {
				b.put(new BlockPos(left, y, z), s.stairs().getDefaultState().with(StairsBlock.FACING, Direction.EAST));
				b.put(new BlockPos(right, y, z), s.stairs().getDefaultState().with(StairsBlock.FACING, Direction.WEST));
			}
			for (int x = left + 1; x < right; x++) {
				b.put(new BlockPos(x, y, 0), s.wall().getDefaultState());
				b.put(new BlockPos(x, y, d - 1), s.wall().getDefaultState());
			}
			left++;
			right--;
			y++;
			if (right - left == 0) {
				for (int z = -1; z <= d; z++) {
					b.put(new BlockPos(left, y - 1, z), s.wall().getDefaultState());
					b.put(new BlockPos(left, y, z), s.slab().getDefaultState().with(SlabBlock.TYPE, SlabType.BOTTOM));
				}
				break;
			}
		}
		// The rich house also has two lanterns hanging from the ridge
		if (tierRich(tier)) {
			for (int z = 2; z <= 6; z += 4) {
				for (int cy = y - 2; cy > 4; cy--) {
					b.put(new BlockPos(w / 2, cy, z), Blocks.CHAIN.getDefaultState());
				}
				b.put(new BlockPos(w / 2, 4, z), Blocks.LANTERN.getDefaultState().with(LanternBlock.HANGING, true));
			}
		}
		// Beds along the back wall, heads against it
		List<BlockPos> beds = new ArrayList<>();
		for (int bx : s.bedXs()) {
			BlockState bed = s.bed().getDefaultState().with(BedBlock.FACING, Direction.SOUTH);
			b.put(new BlockPos(bx, 1, d - 3), bed.with(BedBlock.PART, BedPart.FOOT));
			BlockPos head = new BlockPos(bx, 1, d - 2);
			b.put(head, bed.with(BedBlock.PART, BedPart.HEAD));
			beds.add(head);
		}
		// A few things inside
		b.put(new BlockPos(1, 1, 1), Blocks.CRAFTING_TABLE.getDefaultState());
		b.put(new BlockPos(w - 2, 1, 1), Blocks.BARREL.getDefaultState());
		b.put(new BlockPos(w - 2, 2, 1), Blocks.LANTERN.getDefaultState());
		if (tierRich(tier)) {
			b.put(new BlockPos(2, 1, 1), Blocks.BOOKSHELF.getDefaultState());
			b.put(new BlockPos(w - 3, 1, 1), Blocks.FLOWER_POT.getDefaultState());
		}
		return new Design(w, d, b, new BlockPos(dx, 1, 0), beds);
	}

	private static boolean tierRich(String tier) {
		return tier.equals("HIGH");
	}

	public static BlockRotation rotationFor(Direction front) {
		return switch (front) {
			case EAST -> BlockRotation.CLOCKWISE_90;
			case SOUTH -> BlockRotation.CLOCKWISE_180;
			case WEST -> BlockRotation.COUNTERCLOCKWISE_90;
			default -> BlockRotation.NONE;
		};
	}

	/** Local position → offset from the house's corner after rotating (width × depth swap at 90°). */
	public static BlockPos rotate(BlockPos p, int w, int d, BlockRotation rot) {
		return switch (rot) {
			case CLOCKWISE_90 -> new BlockPos(d - 1 - p.getZ(), p.getY(), p.getX());
			case CLOCKWISE_180 -> new BlockPos(w - 1 - p.getX(), p.getY(), d - 1 - p.getZ());
			case COUNTERCLOCKWISE_90 -> new BlockPos(p.getZ(), p.getY(), w - 1 - p.getX());
			default -> p;
		};
	}
}
