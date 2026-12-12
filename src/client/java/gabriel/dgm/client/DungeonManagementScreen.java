package gabriel.dgm.client;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.client.ui.FlatButton;
import gabriel.dgm.client.ui.ScrollList;
import gabriel.dgm.client.ui.SuggestionDropdown;
import gabriel.dgm.client.ui.UiTheme;
import gabriel.dgm.mobs.DungeonMobEntity;
import gabriel.dgm.mobs.combat.ManaDamage;
import gabriel.dgm.model.CampDefinition;
import gabriel.dgm.model.DungeonDefinition;
import gabriel.dgm.model.FloorScaling;
import gabriel.dgm.model.MineDefinition;
import gabriel.dgm.model.PatrolPoint;
import gabriel.dgm.model.PatrolRoute;
import gabriel.dgm.model.PortalDefinition;
import gabriel.dgm.model.SpawnDefinition;
import gabriel.dgm.model.SpawnStats;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.DefaultAttributeRegistry;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Language;
import net.minecraft.util.math.BlockPos;
import org.lwjgl.glfw.GLFW;

/**
 * Dungeon management GUI. Two views share the right-hand panel:
 * <ul>
 *   <li><b>Spawns</b>, when a dungeon is selected in the sidebar;</li>
 *   <li><b>New dungeon</b>, when none is selected (corner selection + name);</li>
 *   <li><b>Floor scaling</b> (gear button in the title bar), the global per-floor percentages.</li>
 * </ul>
 * All layout is computed from the screen size in {@link #init()}, which Minecraft calls again on resize.
 */
public class DungeonManagementScreen extends Screen {
	private static final String KEY = "gui.dungeonmanager.";
	private static final int MAX_PANEL_WIDTH = 640;
	private static final int MAX_PANEL_HEIGHT = 400;
	private static final int TITLE_HEIGHT = 18;
	private static final int STATUS_HEIGHT = 16;
	private static final int HEADER_HEIGHT = 30;
	private static final int PAD = 6;
	private static final int FIELD_HEIGHT = 16;
	private static final int ROW_STEP = 20;

	private static final int TAB_HEIGHT = 12;
	private static final int STAT_LABEL_WIDTH = 38;

	private enum StatusKind { NEUTRAL, SUCCESS, ERROR }

	private enum FormTab { GENERAL, STATS }

	private static FormTab formTab = FormTab.GENERAL;

	/**
	 * What the dungeon view shows. SPAWNS and CAMPS are the same section on screen (phase 37): the camp tree on the
	 * left, with the form of the selected spawn (SPAWNS) or of the selected camp (CAMPS) on the right.
	 */
	private enum Section { SPAWNS, MINES, CAMPS, ROUTES, PORTALS }

	private static Section section = Section.CAMPS;
	/** Groups of the camp tree that show their spawns (lower-case camp IDs; "" = the spawns without a camp). */
	private static final Set<String> expandedCamps = new HashSet<>();
	/** Group whose "+ Spawn" row opened the empty spawn form (lower-case camp ID), or null. */
	private static String newSpawnGroup;

	/** One row of the camp tree: a group (a camp, or "" for the spawns without one), a spawn, or "+ Spawn". */
	private record CampTreeRow(Kind kind, String campId, String spawnId) {
		private enum Kind { GROUP, SPAWN, ADD_SPAWN }
	}
	private static String selectedMineId = "";
	private static String pendingMineSelection = "";
	private static String selectedPortalId = "";
	private static String pendingPortalSelection = "";
	/** Yaw of the portal destination: set by its "Here" button (the form has no field for it). */
	private static float portalYawDraft;
	private static String selectedCampId = "";
	/** Purple of the boss zones (list tag; the highlight uses the same hue). */
	private static final int BOSS_TAG_COLOR = 0xFFC77DFF;
	private static String pendingCampSelection = "";
	private static String selectedRouteId = "";
	private static String pendingRouteSelection = "";
	/**
	 * Route being edited (phase 24). Static, like the rest of the UI state, so it survives closing the GUI to walk to
	 * the next point; it only reaches the server with Add / Save.
	 */
	private static final List<PatrolPoint> routeDraft = new ArrayList<>();
	private static int routeDraftIndex = -1;
	private static PatrolRoute.Mode routeDraftMode = PatrolRoute.Mode.PING_PONG;
	private static String routeDraftId = "";

	// Server state and UI selection are static so they survive closing and reopening the screen.
	private static List<DungeonDefinition> serverDungeons = List.of();
	private static BlockPos serverPos1;
	private static BlockPos serverPos2;
	private static String selectionDimension = "";
	private static Text statusText = Text.translatable(KEY + "status.connecting");
	private static StatusKind statusKind = StatusKind.NEUTRAL;
	private static String selectedDungeonName = "";
	private static String selectedSpawnId = "";
	private static String pendingDungeonSelection = "";
	private static String pendingSpawnSelection = "";
	/** Global per-floor scaling as last sent by the server. */
	private static FloorScaling serverScaling = new FloorScaling();
	/** Chest loot tables of the mod known to the server ({@code dungeonmanager:chests/...}), for the Loot field. */
	private static List<Identifier> serverLootTables = List.of();
	/** True while the right panel shows the floor scaling settings (no dungeon selected then). */
	private static boolean settingsView;
	/** Floors shown in the scaling preview. */
	private static final int[] PREVIEW_FLOORS = {10, 20, 50, 100};

	// Layout (recomputed in init)
	private int panelX;
	private int panelY;
	private int panelWidth;
	private int panelHeight;
	private int sidebarWidth;
	private int detailX;
	private int detailWidth;
	private int bodyY;
	private int bodyBottom;
	private int contentY;
	private int spawnListX;
	private int spawnListWidth;
	private int formX;
	private int formWidth;
	private int labelWidth;
	/** Top of the spawn form rows (below the General / Stats tabs). */
	private int formTop;
	private int statColumnWidth;

	private final List<TextFieldWidget> framedFields = new ArrayList<>();
	private final List<FlatButton> spawnViewButtons = new ArrayList<>();
	private final List<FlatButton> createViewButtons = new ArrayList<>();
	private final List<TextFieldWidget> spawnViewFields = new ArrayList<>();
	private final List<TextFieldWidget> createViewFields = new ArrayList<>();
	private final List<TextFieldWidget> generalTabFields = new ArrayList<>();
	private final List<FlatButton> generalTabButtons = new ArrayList<>();
	private final List<TextFieldWidget> statsTabFields = new ArrayList<>();
	private final Map<SpawnStats.Stat, TextFieldWidget> statFields = new EnumMap<>(SpawnStats.Stat.class);
	private TextFieldWidget customNameField;
	private FlatButton generalTabButton;
	private FlatButton statsTabButton;

	private ScrollList<DungeonDefinition> dungeonList;
	private ScrollList<MineDefinition> mineList;
	/** Camps with their spawns (phase 37): it replaces the old spawn list and camp list. */
	private ScrollList<CampTreeRow> campTree;

	// Camps / Mines / Routes switch and the widgets of each section
	private FlatButton minesSectionButton;
	private FlatButton campsSectionButton;
	private final List<FlatButton> spawnSectionButtons = new ArrayList<>();
	private final List<FlatButton> mineViewButtons = new ArrayList<>();
	private final List<TextFieldWidget> mineViewFields = new ArrayList<>();
	private final List<FlatButton> campViewButtons = new ArrayList<>();
	private final List<TextFieldWidget> campViewFields = new ArrayList<>();
	private FlatButton routesSectionButton;
	private final List<FlatButton> routeViewButtons = new ArrayList<>();
	private final List<TextFieldWidget> routeViewFields = new ArrayList<>();
	// Portals (phase 41)
	private FlatButton portalsSectionButton;
	private ScrollList<PortalDefinition> portalList;
	private final List<FlatButton> portalViewButtons = new ArrayList<>();
	private final List<TextFieldWidget> portalViewFields = new ArrayList<>();
	private TextFieldWidget portalIdField;
	private final TextFieldWidget[] portalCornerFields = new TextFieldWidget[6];
	private final TextFieldWidget[] portalDestFields = new TextFieldWidget[3];
	private TextFieldWidget portalDimField;
	private TextFieldWidget portalTimeField;
	private TextFieldWidget portalItemsField;
	private FlatButton savePortalButton;
	private FlatButton openPortalButton;
	private FlatButton closePortalButton;
	private FlatButton removePortalButton;
	private int portalButtonsBottom;
	private boolean confirmPortalDelete;

	// Route view
	private ScrollList<PatrolRoute> routeList;
	private ScrollList<Integer> pointList;
	private TextFieldWidget routeIdField;
	private FlatButton routeModeButton;
	/** X, Y, Z and pause (seconds) of the selected point. */
	private final TextFieldWidget[] routePointFields = new TextFieldWidget[4];
	/** True while the point fields are filled from the draft (their change listeners must not write back). */
	private boolean loadingPointFields;
	private FlatButton addPointButton;
	private FlatButton movePointUpButton;
	private FlatButton movePointDownButton;
	private FlatButton removePointButton;
	private FlatButton saveRouteButton;
	private FlatButton removeRouteButton;
	private boolean confirmRouteDelete;
	private int routeButtonsBottom;
	private int pointListTop;
	private int pointFieldsRow;

	// Camp view
	private TextFieldWidget campIdField;
	private final TextFieldWidget[] campCornerFields = new TextFieldWidget[6];
	private TextFieldWidget campCooldownField;
	/** Loot table of the camp chests (empty = they open empty). */
	private TextFieldWidget campLootField;
	/** Type chosen in the camp form (camp or boss zone). */
	private CampDefinition.Type campFormType = CampDefinition.Type.CAMP;
	private FlatButton campTypeButton;
	private FlatButton saveCampButton;
	private FlatButton resetCampButton;
	private FlatButton toggleCampButton;
	private FlatButton removeCampButton;
	private boolean confirmCampDelete;
	/** Bottom of the camp buttons, for the info line below them. */
	private int campButtonsBottom;

	// Mine view
	private TextFieldWidget mineIdField;
	private final TextFieldWidget[] mineCornerFields = new TextFieldWidget[6];
	private TextFieldWidget mineIntervalField;
	private TextFieldWidget mineFillerField;
	private TextFieldWidget mineExtraField;
	private FlatButton saveMineButton;
	private FlatButton captureMineButton;
	private FlatButton restoreMineButton;
	private FlatButton toggleMineButton;
	private FlatButton removeMineButton;
	private boolean confirmMineDelete;
	/** Bottom of the mine buttons, for the info line below them. */
	private int mineButtonsBottom;

	// New-dungeon view
	private TextFieldWidget dungeonNameField;
	private TextFieldWidget regionXField;
	private TextFieldWidget regionYField;
	private TextFieldWidget regionZField;

	// Spawn view
	private TextFieldWidget spawnIdField;
	private TextFieldWidget entityIdField;
	private TextFieldWidget spawnXField;
	private TextFieldWidget spawnYField;
	private TextFieldWidget spawnZField;
	private TextFieldWidget intervalField;
	private TextFieldWidget amountField;
	/** Camp of the spawn (empty = standalone spawn). */
	private TextFieldWidget spawnCampField;
	/** Patrol route of the spawn (empty = no route). */
	private TextFieldWidget spawnRouteField;
	private FlatButton highlightButton;
	private FlatButton deleteDungeonButton;
	private FlatButton saveSpawnButton;
	private FlatButton toggleSpawnButton;
	private FlatButton removeSpawnButton;

	private boolean confirmDungeonDelete;

	// Floor of the selected dungeon (header) and the scaling view
	private TextFieldWidget floorField;
	private FlatButton saveFloorButton;
	/** Dungeon and floor the floor field was last filled from, to refill it when either changes. */
	private String floorFieldDungeon;
	private int floorFieldValue = -1;
	private TextFieldWidget scalingHealthField;
	private TextFieldWidget scalingDamageField;
	private TextFieldWidget scalingRegenField;
	private final List<TextFieldWidget> scalingFields = new ArrayList<>();
	private FlatButton saveScalingButton;
	private FlatButton scalingViewButton;
	private boolean confirmSpawnDelete;

	// Autocomplete lists: the mob of a spawn (only the mod's own mobs) and the loot table of a camp (only the
	// mod's chest tables, sent by the server).
	private SuggestionDropdown<Identifier> entityDropdown;
	private SuggestionDropdown<LootOption> lootDropdown;
	/** Routes of the dungeon for the spawn's Route field ("" = no route). */
	private SuggestionDropdown<String> routeDropdown;

	/** One entry of the Loot autocomplete: a chest loot table of the mod, or none (the chests open empty). */
	private record LootOption(Identifier id) {
	}

	private static final LootOption NO_LOOT = new LootOption(null);

	public DungeonManagementScreen() {
		super(Text.translatable(KEY + "title"));
	}

	public static void updateLootTables(List<Identifier> lootTables) {
		serverLootTables = List.copyOf(lootTables);
	}

	public static void updateServerState(List<DungeonDefinition> dungeons, BlockPos pos1, BlockPos pos2,
			String dimension, FloorScaling scaling, boolean success, String message) {
		serverDungeons = List.copyOf(dungeons);
		serverScaling = scaling;
		serverPos1 = pos1;
		serverPos2 = pos2;
		selectionDimension = dimension;
		statusText = Text.literal(message);
		statusKind = success ? StatusKind.SUCCESS : StatusKind.ERROR;
		SpawnHighlightRenderer.updateDungeons(dungeons);
		SpawnHighlightRenderer.updateSelection(pos1, pos2, dimension);

		if (!pendingDungeonSelection.isEmpty() && findDungeon(pendingDungeonSelection).isPresent()) {
			selectDungeonStatic(pendingDungeonSelection);
		}
		pendingDungeonSelection = "";
		if (!pendingSpawnSelection.isEmpty()) {
			Optional<DungeonDefinition> dungeon = findDungeon(selectedDungeonName);
			Optional<SpawnDefinition> saved = dungeon.flatMap(d -> d.getSpawn(pendingSpawnSelection));
			if (saved.isPresent()) {
				selectedSpawnId = saved.get().getId();
				newSpawnGroup = null;
				// Show the saved spawn in its group (new, or moved to another camp).
				expandedCamps.add(spawnGroupKey(dungeon.get(), saved.get()));
			}
		}
		pendingSpawnSelection = "";
		if (!pendingMineSelection.isEmpty()
				&& findDungeon(selectedDungeonName).flatMap(d -> d.getMine(pendingMineSelection)).isPresent()) {
			selectedMineId = pendingMineSelection;
		}
		pendingMineSelection = "";
		if (!pendingPortalSelection.isEmpty()
				&& findDungeon(selectedDungeonName).flatMap(d -> d.getPortal(pendingPortalSelection)).isPresent()) {
			selectedPortalId = pendingPortalSelection;
		}
		pendingPortalSelection = "";
		if (!pendingCampSelection.isEmpty()
				&& findDungeon(selectedDungeonName).flatMap(d -> d.getCamp(pendingCampSelection)).isPresent()) {
			selectedCampId = pendingCampSelection;
			expandedCamps.add(groupKey(pendingCampSelection));
		}
		pendingCampSelection = "";
		if (!pendingRouteSelection.isEmpty()
				&& findDungeon(selectedDungeonName).flatMap(d -> d.getRoute(pendingRouteSelection)).isPresent()) {
			selectedRouteId = findDungeon(selectedDungeonName).flatMap(d -> d.getRoute(pendingRouteSelection))
				.map(PatrolRoute::getId).orElse(pendingRouteSelection);
			routeDraftId = selectedRouteId;
		}
		pendingRouteSelection = "";
		if (findDungeon(selectedDungeonName).isEmpty()) {
			selectDungeonStatic("");
		} else {
			if (findSelectedSpawn().isEmpty()) {
				selectedSpawnId = "";
			}
			if (findSelectedMine().isEmpty()) {
				selectedMineId = "";
			}
			if (findSelectedPortal().isEmpty()) {
				selectedPortalId = "";
			}
			if (findSelectedCamp().isEmpty()) {
				selectedCampId = "";
			}
			if (findSelectedRoute().isEmpty()) {
				selectedRouteId = "";
			}
		}
	}

	private static void selectDungeonStatic(String name) {
		if (!name.isEmpty()) {
			settingsView = false;
		}
		boolean otherDungeon = !name.equalsIgnoreCase(selectedDungeonName);
		selectedDungeonName = name;
		selectedSpawnId = "";
		selectedMineId = "";
		selectedPortalId = "";
		selectedCampId = "";
		newSpawnGroup = null;
		if (section == Section.SPAWNS) {
			section = Section.CAMPS;
		}
		if (otherDungeon) {
			expandedCamps.clear();
			// The route being edited belongs to the previous dungeon.
			selectedRouteId = "";
			clearRouteDraft();
		}
		SpawnHighlightRenderer.selectDungeon(name);
	}

	// ------------------------------------------------------------------ layout & widgets

	@Override
	protected void init() {
		framedFields.clear();
		spawnViewButtons.clear();
		createViewButtons.clear();
		spawnViewFields.clear();
		createViewFields.clear();
		generalTabFields.clear();
		generalTabButtons.clear();
		statsTabFields.clear();
		statFields.clear();
		spawnSectionButtons.clear();
		mineViewButtons.clear();
		mineViewFields.clear();
		campViewButtons.clear();
		campViewFields.clear();
		routeViewButtons.clear();
		routeViewFields.clear();
		portalViewButtons.clear();
		portalViewFields.clear();
		scalingFields.clear();
		floorFieldDungeon = null;
		floorFieldValue = -1;

		panelWidth = Math.min(this.width - 16, MAX_PANEL_WIDTH);
		panelHeight = Math.min(this.height - 16, MAX_PANEL_HEIGHT);
		panelX = (this.width - panelWidth) / 2;
		panelY = (this.height - panelHeight) / 2;
		bodyY = panelY + TITLE_HEIGHT;
		bodyBottom = panelY + panelHeight - STATUS_HEIGHT;
		sidebarWidth = Math.max(100, Math.min(150, panelWidth * 28 / 100));
		detailX = panelX + sidebarWidth + 1;
		detailWidth = panelWidth - sidebarWidth - 1;
		contentY = bodyY + HEADER_HEIGHT + PAD;

		initTitleBar();
		initSidebar();
		initHeader();
		initSpawnView();
		initMineView();
		initCampView();
		initRouteView();
		initPortalView();
		initCreateView();
		initScalingView();

		SpawnHighlightRenderer.selectDungeon(selectedDungeonName);
		findSelectedSpawn().ifPresentOrElse(this::populateSpawnFields, this::clearSpawnFields);
		findSelectedMine().ifPresentOrElse(this::populateMineFields, this::clearMineFields);
		findSelectedPortal().ifPresentOrElse(this::populatePortalFields, this::clearPortalFields);
		findSelectedCamp().ifPresentOrElse(this::populateCampFields, this::clearCampFields);
		loadRouteDraftIntoFields();
		DungeonClientNetworking.sendAction("refresh", "", "", "", 0, 0, 0, 0, 0);
	}

	private void initTitleBar() {
		int buttonSize = 14;
		int y = panelY + 2;
		addDrawableChild(new FlatButton(panelX + panelWidth - buttonSize - 2, y, buttonSize, buttonSize,
			Text.literal("✕"), button -> close(), FlatButton.Style.GHOST));
		addDrawableChild(new FlatButton(panelX + panelWidth - 2 * buttonSize - 4, y, buttonSize, buttonSize,
			Text.literal("↻"), button -> DungeonClientNetworking.sendAction("refresh", "", "", "", 0, 0, 0, 0, 0),
			FlatButton.Style.GHOST));
		scalingViewButton = addDrawableChild(new FlatButton(panelX + panelWidth - 3 * buttonSize - 6, y, buttonSize,
			buttonSize, Text.literal("⚙"), button -> openScalingView(), FlatButton.Style.GHOST));
	}

	private void openScalingView() {
		selectDungeonStatic("");
		settingsView = true;
		resetConfirmations();
		populateScalingFields();
		setFocused(null);
	}

	private void initSidebar() {
		int x = panelX + 4;
		int width = sidebarWidth - 8;
		int buttonY = bodyBottom - PAD - FIELD_HEIGHT;
		addDrawableChild(new FlatButton(x, buttonY, width, FIELD_HEIGHT,
			Text.translatable(KEY + "new_dungeon"), button -> {
				settingsView = false;
				selectDungeonStatic("");
				resetConfirmations();
				setFocused(null);
			}, FlatButton.Style.NORMAL));

		dungeonList = new ScrollList<>(
			(context, dungeon, rowX, rowY, rowWidth, selected, hovered) -> {
				String count = Integer.toString(dungeon.getSpawns().size());
				int countWidth = textRenderer.getWidth(count);
				// Floor tag (F5 / P5) next to the spawn count
				Text floorTag = dungeon.hasFloor() ? Text.translatable(KEY + "floor_tag", dungeon.getFloor()) : null;
				int floorWidth = floorTag == null ? 0 : textRenderer.getWidth(floorTag) + 6;
				UiTheme.drawTrimmed(context, textRenderer, Text.literal(dungeon.getName()), rowX + 6, rowY + 3,
					rowWidth - countWidth - floorWidth - 14, selected ? UiTheme.TEXT : 0xFFC8CBD2);
				if (floorTag != null) {
					context.drawText(textRenderer, floorTag, rowX + rowWidth - countWidth - floorWidth - 4, rowY + 3,
						UiTheme.ACCENT, false);
				}
				context.drawText(textRenderer, count, rowX + rowWidth - countWidth - 4, rowY + 3, UiTheme.TEXT_DIM, false);
			},
			dungeon -> dungeon.getName().equalsIgnoreCase(selectedDungeonName),
			dungeon -> {
				selectDungeonStatic(dungeon.getName());
				mineList.resetScroll();
				portalList.resetScroll();
				campTree.resetScroll();
				routeList.resetScroll();
				pointList.resetScroll();
				resetConfirmations();
				clearSpawnFields();
				clearMineFields();
				clearCampFields();
				loadRouteDraftIntoFields();
				setFocused(null);
			},
			Text.translatable(KEY + "no_dungeons"));
		int listY = bodyY + 18;
		dungeonList.setBounds(x, listY, width, buttonY - 4 - listY);
	}

	private void initHeader() {
		int y = bodyY + 7;
		int right = detailX + detailWidth - PAD;
		deleteDungeonButton = addDrawableChild(new FlatButton(right - 56, y, 56, FIELD_HEIGHT,
			Text.translatable(KEY + "delete"), button -> {
				if (selectedDungeonName.isEmpty()) {
					return;
				}
				if (confirmDungeonDelete) {
					DungeonClientNetworking.sendAction("delete", selectedDungeonName, "", "", 0, 0, 0, 0, 0);
					selectDungeonStatic("");
					resetConfirmations();
				} else {
					confirmDungeonDelete = true;
					setLocalStatus(Text.translatable(KEY + "confirm.delete_dungeon"), StatusKind.NEUTRAL);
				}
			}, FlatButton.Style.NORMAL));
		highlightButton = addDrawableChild(new FlatButton(right - 56 - 4 - 84, y, 84, FIELD_HEIGHT,
			highlightText(), button -> {
				SpawnHighlightRenderer.toggle();
				button.setMessage(highlightText());
			}, FlatButton.Style.NORMAL));
		spawnViewButtons.add(deleteDungeonButton);
		spawnViewButtons.add(highlightButton);

		// Floor of the dungeon: field + save button, left of the highlight button
		int saveX = highlightButton.getX() - 6 - 16;
		saveFloorButton = addDrawableChild(new FlatButton(saveX, y, 16, FIELD_HEIGHT, Text.literal("✓"),
			button -> sendFloor(), FlatButton.Style.NORMAL));
		spawnViewButtons.add(saveFloorButton);
		floorField = field(saveX - 2 - 34, y, 34, 3);
	}

	private void sendFloor() {
		if (selectedDungeonName.isEmpty()) {
			return;
		}
		DungeonClientNetworking.sendAction("set_floor", selectedDungeonName, floorField.getText().trim(), "",
			0, 0, 0, 0, 0);
		setFocused(null);
	}

	/** Empty (no floor) or a whole number in the allowed range. */
	private boolean isFloorFieldInvalid() {
		String text = floorField.getText().trim();
		if (text.isEmpty()) {
			return false;
		}
		try {
			return !FloorScaling.isValidFloor(Integer.parseInt(text));
		} catch (NumberFormatException exception) {
			return true;
		}
	}

	private void initScalingView() {
		int x = detailX + PAD;
		int valueX = x + 96;
		int fieldWidth = 56;
		int row = contentY;
		scalingHealthField = scalingField(valueX, row, fieldWidth);
		scalingDamageField = scalingField(valueX, row + ROW_STEP, fieldWidth);
		scalingRegenField = scalingField(valueX, row + 2 * ROW_STEP, fieldWidth);
		saveScalingButton = addDrawableChild(new FlatButton(valueX, row + 3 * ROW_STEP, 76, FIELD_HEIGHT,
			Text.translatable(KEY + "scaling.save"), button -> {
				DungeonClientNetworking.sendAction("save_scaling", "", scalingHealthField.getText().trim().replace(',', '.'),
					scalingDamageField.getText().trim().replace(',', '.'), scalingRegenField.getText().trim().replace(',', '.'),
					"", "", 0, 0, 0, 0, 0, null);
				setFocused(null);
			}, FlatButton.Style.PRIMARY));
		if (settingsView) {
			populateScalingFields();
		}
	}

	private TextFieldWidget scalingField(int x, int y, int width) {
		TextFieldWidget field = field(x, y, width, 8);
		scalingFields.add(field);
		return field;
	}

	private void populateScalingFields() {
		scalingHealthField.setText(format(serverScaling.getHealthPercent()));
		scalingDamageField.setText(format(serverScaling.getDamagePercent()));
		scalingRegenField.setText(format(serverScaling.getRegenPercent()));
	}

	/** Percentage typed in a scaling field, or null when it is not a valid one. */
	private static Double parsePercent(TextFieldWidget field) {
		try {
			double value = Double.parseDouble(field.getText().trim().replace(',', '.'));
			return FloorScaling.isValidPercent(value) ? value : null;
		} catch (NumberFormatException exception) {
			return null;
		}
	}

	private static String formatMultiplier(double value) {
		String pattern = value < 10.0D ? "%.2f" : value < 100.0D ? "%.1f" : "%.0f";
		return String.format(Locale.ROOT, pattern, value);
	}

	private void initSpawnView() {
		spawnListX = detailX + PAD;
		spawnListWidth = Math.max(96, Math.min(150, detailWidth * 32 / 100));
		formX = spawnListX + spawnListWidth + 8;
		formWidth = detailX + detailWidth - PAD - formX;
		labelWidth = 50;
		int fieldX = formX + labelWidth;
		int fieldWidth = formWidth - labelWidth;

		FlatButton newSpawn = addDrawableChild(new FlatButton(spawnListX + spawnListWidth - 14, contentY - 2, 14, 12,
			Text.literal("+"), button -> {
				resetConfirmations();
				if (section == Section.MINES) {
					selectedMineId = "";
					clearMineFields();
					setFocused(mineIdField);
				} else if (section == Section.PORTALS) {
					selectedPortalId = "";
					clearPortalFields();
					setFocused(portalIdField);
				} else if (section == Section.ROUTES) {
					selectedRouteId = "";
					clearRouteDraft();
					loadRouteDraftIntoFields();
					pointList.resetScroll();
					setFocused(routeIdField);
				} else {
					// Camps section: "+" adds a camp; spawns are added with the "+ Spawn" row of their group.
					section = Section.CAMPS;
					selectedCampId = "";
					clearCampFields();
					setFocused(campIdField);
				}
			}, FlatButton.Style.NORMAL));
		spawnViewButtons.add(newSpawn);

		// Camps / Mines / Routes switch, where the list caption used to be: Camps on the first row (its label is the
		// longest), Mines and Routes on the second.
		int switchWidth = (spawnListWidth - 4) / 3;
		int switchRow2 = contentY - 2 + TAB_HEIGHT + 2;
		campsSectionButton = addDrawableChild(new FlatButton(spawnListX, contentY - 2, spawnListWidth - 18,
			TAB_HEIGHT, Text.translatable(KEY + "section.camps"), button -> {
				if (section != Section.SPAWNS && section != Section.CAMPS) {
					// Back to the form that was open in the camp tree.
					section = selectedSpawnId.isEmpty() && newSpawnGroup == null ? Section.CAMPS : Section.SPAWNS;
				}
				resetConfirmations();
			}, FlatButton.Style.NORMAL));
		minesSectionButton = addDrawableChild(new FlatButton(spawnListX, switchRow2, switchWidth, TAB_HEIGHT,
			Text.translatable(KEY + "section.mines"), button -> {
				section = Section.MINES;
				resetConfirmations();
			}, FlatButton.Style.NORMAL));
		routesSectionButton = addDrawableChild(new FlatButton(spawnListX + switchWidth + 2, switchRow2,
			switchWidth, TAB_HEIGHT, Text.translatable(KEY + "section.routes"), button -> {
				section = Section.ROUTES;
				resetConfirmations();
			}, FlatButton.Style.NORMAL));
		portalsSectionButton = addDrawableChild(new FlatButton(spawnListX + 2 * (switchWidth + 2), switchRow2,
			spawnListWidth - 2 * (switchWidth + 2), TAB_HEIGHT, Text.translatable(KEY + "section.portals"), button -> {
				section = Section.PORTALS;
				resetConfirmations();
			}, FlatButton.Style.NORMAL));
		spawnViewButtons.add(portalsSectionButton);
		spawnViewButtons.add(routesSectionButton);
		spawnViewButtons.add(minesSectionButton);
		spawnViewButtons.add(campsSectionButton);

		campTree = new ScrollList<>(this::renderCampTreeRow, this::isCampTreeRowSelected, this::selectCampTreeRow,
			Text.translatable(KEY + "no_camps"));
		campTree.setBounds(spawnListX, listTop(), spawnListWidth, bodyBottom - PAD - listTop());

		// General / Stats tabs
		int tabWidth = Math.min(70, (formWidth - 4) / 2);
		generalTabButton = addDrawableChild(new FlatButton(formX, contentY - 2, tabWidth, TAB_HEIGHT,
			Text.translatable(KEY + "tab.general"), button -> formTab = FormTab.GENERAL, FlatButton.Style.NORMAL));
		statsTabButton = addDrawableChild(new FlatButton(formX + tabWidth + 4, contentY - 2, tabWidth, TAB_HEIGHT,
			Text.translatable(KEY + "tab.stats"), button -> formTab = FormTab.STATS, FlatButton.Style.NORMAL));
		spawnViewButtons.add(generalTabButton);
		spawnViewButtons.add(statsTabButton);
		spawnSectionButtons.add(generalTabButton);
		spawnSectionButtons.add(statsTabButton);
		formTop = contentY + TAB_HEIGHT + 4;

		int row = formTop;
		spawnIdField = generalField(fieldX, row, fieldWidth, 32);
		row += ROW_STEP;
		entityIdField = generalField(fieldX, row, fieldWidth, 256);
		entityDropdown = new SuggestionDropdown<Identifier>(entityIdField, FIELD_HEIGHT, () -> bodyBottom,
			() -> findSelectedDungeon().isPresent() && formTab == FormTab.GENERAL,
			text -> computeEntitySuggestions(),
			id -> Text.translatable(Registries.ENTITY_TYPE.get(id).getTranslationKey()),
			Identifier::getPath,
			(id, text) -> id.equals(Identifier.tryParse(text)),
			id -> entityIdField.setText(id.toString()))
			.withCompletion(Identifier::toString, () -> !isEntityIdValid());
		row += ROW_STEP;
		int hereWidth = 40;
		int coordWidth = (fieldWidth - hereWidth - 12) / 3;
		spawnXField = generalField(fieldX, row, coordWidth, 16);
		spawnYField = generalField(fieldX + coordWidth + 4, row, coordWidth, 16);
		spawnZField = generalField(fieldX + 2 * (coordWidth + 4), row, coordWidth, 16);
		FlatButton hereButton = addDrawableChild(new FlatButton(fieldX + fieldWidth - hereWidth, row, hereWidth, FIELD_HEIGHT,
			Text.translatable(KEY + "here"), button -> fillWithPlayerPosition(spawnXField, spawnYField, spawnZField, true),
			FlatButton.Style.NORMAL));
		spawnViewButtons.add(hereButton);
		generalTabButtons.add(hereButton);
		row += ROW_STEP;
		intervalField = generalField(fieldX, row, 48, 8);
		int intervalRow = row;
		row += ROW_STEP;
		amountField = generalField(fieldX, row, 48, 2);
		int campLabelWidth = Math.max(textRenderer.getWidth(Text.translatable(KEY + "spawn.camp")),
			textRenderer.getWidth(Text.translatable(KEY + "spawn.route"))) + 6;
		int campX = fieldX + 48 + 12 + campLabelWidth;
		// The route shares the interval's row: the interval's hint is trimmed to the space before it.
		int routeX = Math.max(campX, fieldX + fieldWidth / 2);
		spawnRouteField = generalField(routeX, intervalRow, Math.max(30, fieldX + fieldWidth - routeX), 32);
		routeDropdown = new SuggestionDropdown<String>(spawnRouteField, FIELD_HEIGHT, () -> bodyBottom,
			() -> findSelectedDungeon().isPresent() && formTab == FormTab.GENERAL && section == Section.SPAWNS,
			this::computeRouteSuggestions,
			id -> id.isEmpty() ? Text.translatable(KEY + "spawn.route_none") : Text.literal(id),
			id -> findSelectedDungeon().flatMap(d -> d.getRoute(id))
				.map(route -> Text.translatable(KEY + "route.points_count", route.getPoints().size()).getString())
				.orElse(""),
			(id, text) -> id.equalsIgnoreCase(text.trim()),
			id -> spawnRouteField.setText(id));
		spawnCampField = generalField(campX, row, Math.max(30, fieldX + fieldWidth - campX), 32);

		// Stats tab: two columns of numeric stats (the 9th, mana damage, alone on the left of the 5th row), then the
		// custom name on the right of that row.
		statColumnWidth = (formWidth - 6) / 2;
		int statFieldWidth = statColumnWidth - STAT_LABEL_WIDTH;
		SpawnStats.Stat[] stats = SpawnStats.Stat.values();
		for (int i = 0; i < stats.length; i++) {
			int columnX = formX + (i % 2) * (statColumnWidth + 6);
			int statRow = formTop + (i / 2) * ROW_STEP;
			TextFieldWidget field = spawnField(columnX + STAT_LABEL_WIDTH, statRow, statFieldWidth, 12);
			statsTabFields.add(field);
			statFields.put(stats[i], field);
		}
		int nameX = formX + statColumnWidth + 6;
		customNameField = spawnField(nameX + STAT_LABEL_WIDTH, formTop + 4 * ROW_STEP, statFieldWidth,
			SpawnStats.MAX_NAME_LENGTH);
		statsTabFields.add(customNameField);
		row = formTop + 5 * ROW_STEP + 4;

		int buttonWidth = (formWidth - 8) / 3;
		saveSpawnButton = addDrawableChild(new FlatButton(formX, row, buttonWidth, FIELD_HEIGHT,
			Text.translatable(KEY + "spawn.add"), button -> sendSpawnUpdate(), FlatButton.Style.PRIMARY));
		toggleSpawnButton = addDrawableChild(new FlatButton(formX + buttonWidth + 4, row, buttonWidth, FIELD_HEIGHT,
			Text.translatable(KEY + "spawn.pause"), button -> {
				if (!selectedDungeonName.isEmpty() && !selectedSpawnId.isEmpty()) {
					DungeonClientNetworking.sendAction("toggle_spawn", selectedDungeonName, selectedSpawnId, "", 0, 0, 0, 0, 0);
				}
			}, FlatButton.Style.NORMAL));
		removeSpawnButton = addDrawableChild(new FlatButton(formX + 2 * (buttonWidth + 4), row, buttonWidth, FIELD_HEIGHT,
			Text.translatable(KEY + "spawn.remove"), button -> {
				if (selectedDungeonName.isEmpty() || selectedSpawnId.isEmpty()) {
					return;
				}
				if (confirmSpawnDelete) {
					DungeonClientNetworking.sendAction("remove_spawn", selectedDungeonName, selectedSpawnId, "", 0, 0, 0, 0, 0);
					selectedSpawnId = "";
					clearSpawnFields();
					// Back to the camp form: the tree no longer has the spawn to show.
					section = Section.CAMPS;
					resetConfirmations();
				} else {
					confirmSpawnDelete = true;
					setLocalStatus(Text.translatable(KEY + "confirm.remove_spawn"), StatusKind.NEUTRAL);
				}
			}, FlatButton.Style.NORMAL));
		spawnViewButtons.add(saveSpawnButton);
		spawnViewButtons.add(toggleSpawnButton);
		spawnViewButtons.add(removeSpawnButton);
		spawnSectionButtons.add(hereButton);
		spawnSectionButtons.add(saveSpawnButton);
		spawnSectionButtons.add(toggleSpawnButton);
		spawnSectionButtons.add(removeSpawnButton);
	}

	/** Mine form: same column as the spawn form, without tabs (it starts where the tabs are). */
	private void initMineView() {
		mineList = new ScrollList<>(
			(context, mine, rowX, rowY, rowWidth, selected, hovered) -> {
				boolean enabled = mine.isEnabled();
				context.drawText(textRenderer, enabled ? "●" : "○", rowX + 6, rowY + 3,
					enabled ? UiTheme.SUCCESS : UiTheme.TEXT_DISABLED, false);
				String count = Integer.toString(mine.getOreCount());
				int depleted = mine.getDepletedCount();
				String depletedText = depleted > 0 ? " -" + depleted : "";
				int countWidth = textRenderer.getWidth(count + depletedText);
				UiTheme.drawTrimmed(context, textRenderer, Text.literal(mine.getId()), rowX + 16, rowY + 3,
					rowWidth - 24 - countWidth, enabled ? (selected ? UiTheme.TEXT : 0xFFC8CBD2) : UiTheme.TEXT_DISABLED);
				int countX = rowX + rowWidth - countWidth - 4;
				context.drawText(textRenderer, count, countX, rowY + 3, UiTheme.TEXT_DIM, false);
				if (!depletedText.isEmpty()) {
					context.drawText(textRenderer, depletedText, countX + textRenderer.getWidth(count), rowY + 3,
						UiTheme.ACCENT, false);
				}
			},
			mine -> mine.getId().equalsIgnoreCase(selectedMineId),
			mine -> {
				selectedMineId = mine.getId();
				resetConfirmations();
				populateMineFields(mine);
				setFocused(null);
			},
			Text.translatable(KEY + "no_mines"));
		mineList.setBounds(spawnListX, listTop(), spawnListWidth, bodyBottom - PAD - listTop());

		int fieldX = formX + labelWidth;
		int fieldWidth = formWidth - labelWidth;
		int row = contentY - 2;
		mineIdField = mineField(fieldX, row, fieldWidth, 32);
		int hereWidth = 40;
		int coordWidth = (fieldWidth - hereWidth - 12) / 3;
		for (int corner = 0; corner < 2; corner++) {
			row += ROW_STEP;
			int base = corner * 3;
			for (int axis = 0; axis < 3; axis++) {
				mineCornerFields[base + axis] = mineField(fieldX + axis * (coordWidth + 4), row, coordWidth, 16);
			}
			FlatButton here = addDrawableChild(new FlatButton(fieldX + fieldWidth - hereWidth, row, hereWidth, FIELD_HEIGHT,
				Text.translatable(KEY + "here"), button -> fillWithPlayerPosition(mineCornerFields[base],
					mineCornerFields[base + 1], mineCornerFields[base + 2], false), FlatButton.Style.NORMAL));
			mineViewButtons.add(here);
		}
		// Interval and filler share a row: the filler is usually left on "auto".
		row += ROW_STEP;
		int intervalWidth = 44;
		mineIntervalField = mineField(fieldX, row, intervalWidth, 8);
		int fillerLabelWidth = textRenderer.getWidth(Text.translatable(KEY + "mine.filler")) + 6;
		int fillerX = fieldX + intervalWidth + 12 + fillerLabelWidth;
		mineFillerField = mineField(fillerX, row, Math.max(30, fieldX + fieldWidth - fillerX), 256);
		row += ROW_STEP;
		mineExtraField = mineField(fieldX, row, fieldWidth, 512);
		row += ROW_STEP + 2;

		int buttonWidth = (formWidth - 8) / 3;
		saveMineButton = mineButton(formX, row, buttonWidth, "mine.add", this::sendMineUpdate, FlatButton.Style.PRIMARY);
		captureMineButton = mineButton(formX + buttonWidth + 4, row, buttonWidth, "mine.capture",
			() -> sendSelectedMineAction("capture_mine"), FlatButton.Style.NORMAL);
		restoreMineButton = mineButton(formX + 2 * (buttonWidth + 4), row, buttonWidth, "mine.restore",
			() -> sendSelectedMineAction("restore_mine"), FlatButton.Style.NORMAL);
		row += ROW_STEP;
		toggleMineButton = mineButton(formX, row, buttonWidth, "mine.pause",
			() -> sendSelectedMineAction("toggle_mine"), FlatButton.Style.NORMAL);
		removeMineButton = mineButton(formX + buttonWidth + 4, row, buttonWidth, "mine.remove", () -> {
			if (selectedMineId.isEmpty()) {
				return;
			}
			if (confirmMineDelete) {
				sendSelectedMineAction("remove_mine");
				selectedMineId = "";
				clearMineFields();
				resetConfirmations();
			} else {
				confirmMineDelete = true;
				setLocalStatus(Text.translatable(KEY + "confirm.remove_mine"), StatusKind.NEUTRAL);
			}
		}, FlatButton.Style.NORMAL);
		mineButtonsBottom = row + FIELD_HEIGHT;
	}

	// ------------------------------------------------------------------ portals (phase 41)

	/** Portal form: area corners, destination (position, dimension), open time and required items. */
	private void initPortalView() {
		portalList = new ScrollList<>(
			(context, portal, rowX, rowY, rowWidth, selected, hovered) -> {
				boolean open = portal.isOpen();
				context.drawText(textRenderer, open ? "●" : "○", rowX + 6, rowY + 3,
					open ? UiTheme.ACCENT : UiTheme.TEXT_DISABLED, false);
				String count = portal.getClientFilled() + "/" + portal.getRequiredItems().size();
				int countWidth = textRenderer.getWidth(count);
				UiTheme.drawTrimmed(context, textRenderer, Text.literal(portal.getId()), rowX + 16, rowY + 3,
					rowWidth - 24 - countWidth, selected ? UiTheme.TEXT : 0xFFC8CBD2);
				context.drawText(textRenderer, count, rowX + rowWidth - countWidth - 4, rowY + 3, UiTheme.TEXT_DIM, false);
			},
			portal -> portal.getId().equalsIgnoreCase(selectedPortalId),
			portal -> {
				selectedPortalId = portal.getId();
				resetConfirmations();
				populatePortalFields(portal);
				setFocused(null);
			},
			Text.translatable(KEY + "no_portals"));
		portalList.setBounds(spawnListX, listTop(), spawnListWidth, bodyBottom - PAD - listTop());

		int fieldX = formX + labelWidth;
		int fieldWidth = formWidth - labelWidth;
		int row = contentY - 2;
		portalIdField = portalField(fieldX, row, fieldWidth, 32);
		int hereWidth = 40;
		int coordWidth = (fieldWidth - hereWidth - 12) / 3;
		for (int corner = 0; corner < 3; corner++) {
			row += ROW_STEP;
			TextFieldWidget[] target = corner < 2 ? portalCornerFields : portalDestFields;
			int base = corner < 2 ? corner * 3 : 0;
			for (int axis = 0; axis < 3; axis++) {
				target[base + axis] = portalField(fieldX + axis * (coordWidth + 4), row, coordWidth, 16);
			}
			boolean destination = corner == 2;
			FlatButton here = addDrawableChild(new FlatButton(fieldX + fieldWidth - hereWidth, row, hereWidth, FIELD_HEIGHT,
				Text.translatable(KEY + "here"), button -> {
					fillWithPlayerPosition(target[base], target[base + 1], target[base + 2], destination);
					if (destination && client != null && client.player != null) {
						portalDimField.setText(client.player.getWorld().getRegistryKey().getValue().toString());
						portalYawDraft = client.player.getYaw();
					}
				}, FlatButton.Style.NORMAL));
			portalViewButtons.add(here);
		}
		// Dimension and open time share a row.
		row += ROW_STEP;
		int timeWidth = 44;
		int timeLabelWidth = textRenderer.getWidth(Text.translatable(KEY + "portal.time")) + 6;
		portalTimeField = portalField(fieldX + fieldWidth - timeWidth - 10, row, timeWidth, 8);
		portalDimField = portalField(fieldX, row, Math.max(40, fieldWidth - timeWidth - 10 - timeLabelWidth - 6), 256);
		row += ROW_STEP;
		portalItemsField = portalField(fieldX, row, fieldWidth, 512);
		row += ROW_STEP + 2;

		int buttonWidth = (formWidth - 8) / 3;
		savePortalButton = portalButton(formX, row, buttonWidth, "portal.add", this::sendPortalUpdate,
			FlatButton.Style.PRIMARY);
		openPortalButton = portalButton(formX + buttonWidth + 4, row, buttonWidth, "portal.open",
			() -> sendSelectedPortalAction("open_portal"), FlatButton.Style.NORMAL);
		closePortalButton = portalButton(formX + 2 * (buttonWidth + 4), row, buttonWidth, "portal.close",
			() -> sendSelectedPortalAction("close_portal"), FlatButton.Style.NORMAL);
		row += ROW_STEP;
		removePortalButton = portalButton(formX, row, buttonWidth, "portal.remove", () -> {
			if (selectedPortalId.isEmpty()) {
				return;
			}
			if (confirmPortalDelete) {
				sendSelectedPortalAction("remove_portal");
				selectedPortalId = "";
				clearPortalFields();
				resetConfirmations();
			} else {
				confirmPortalDelete = true;
				setLocalStatus(Text.translatable(KEY + "confirm.remove_portal"), StatusKind.NEUTRAL);
			}
		}, FlatButton.Style.NORMAL);
		portalButtonsBottom = row + FIELD_HEIGHT;
	}

	private FlatButton portalButton(int x, int y, int width, String key, Runnable action, FlatButton.Style style) {
		FlatButton button = addDrawableChild(new FlatButton(x, y, width, FIELD_HEIGHT, Text.translatable(KEY + key),
			pressed -> action.run(), style));
		portalViewButtons.add(button);
		return button;
	}

	private TextFieldWidget portalField(int x, int y, int width, int maxLength) {
		TextFieldWidget field = field(x, y, width, maxLength);
		portalViewFields.add(field);
		return field;
	}

	private void sendPortalUpdate() {
		if (selectedDungeonName.isEmpty()) {
			setLocalStatus(Text.translatable(KEY + "error.select_dungeon"), StatusKind.ERROR);
			return;
		}
		try {
			int[] coords = new int[6];
			for (int i = 0; i < 6; i++) {
				coords[i] = Integer.parseInt(portalCornerFields[i].getText().trim());
			}
			double x = Double.parseDouble(portalDestFields[0].getText().trim());
			double y = Double.parseDouble(portalDestFields[1].getText().trim());
			double z = Double.parseDouble(portalDestFields[2].getText().trim());
			int seconds = (int) Math.min(Integer.MAX_VALUE, Math.round(parseSeconds(portalTimeField.getText())));
			boolean updating = findSelectedPortal().isPresent();
			String portalId = portalIdField.getText().trim();
			DungeonClientNetworking.sendPortalAction(updating ? "update_portal" : "add_portal", selectedDungeonName,
				portalId, updating ? selectedPortalId : "", new BlockPos(coords[0], coords[1], coords[2]),
				new BlockPos(coords[3], coords[4], coords[5]), portalDimField.getText().trim(), x, y, z, portalYawDraft,
				portalItemsField.getText().trim(), seconds);
			pendingPortalSelection = portalId;
			resetConfirmations();
		} catch (NumberFormatException exception) {
			setLocalStatus(Text.translatable(KEY + "error.portal_numbers"), StatusKind.ERROR);
		}
	}

	/** Open, close (reset) or remove the selected portal (the server only needs its ID). */
	private void sendSelectedPortalAction(String action) {
		if (selectedDungeonName.isEmpty() || selectedPortalId.isEmpty()) {
			return;
		}
		DungeonClientNetworking.sendPortalAction(action, selectedDungeonName, selectedPortalId, "", BlockPos.ORIGIN,
			BlockPos.ORIGIN, "", 0, 0, 0, 0, "", 0);
	}

	private void populatePortalFields(PortalDefinition portal) {
		portalIdField.setText(portal.getId());
		BlockPos min = portal.getMin();
		BlockPos max = portal.getMax();
		int[] values = { min.getX(), min.getY(), min.getZ(), max.getX(), max.getY(), max.getZ() };
		for (int i = 0; i < 6; i++) {
			portalCornerFields[i].setText(Integer.toString(values[i]));
		}
		portalDestFields[0].setText(format(portal.getDestinationX()));
		portalDestFields[1].setText(format(portal.getDestinationY()));
		portalDestFields[2].setText(format(portal.getDestinationZ()));
		portalYawDraft = portal.getDestinationYaw();
		portalDimField.setText(portal.getDestinationDimension());
		portalTimeField.setText(Integer.toString(portal.getOpenSeconds()));
		portalItemsField.setText(String.join(", ", portal.getRequiredItems()));
	}

	private void clearPortalFields() {
		portalIdField.setText("");
		for (TextFieldWidget field : portalCornerFields) {
			field.setText("");
		}
		for (TextFieldWidget field : portalDestFields) {
			field.setText("");
		}
		portalYawDraft = 0.0F;
		portalDimField.setText(client != null && client.player != null
			? client.player.getWorld().getRegistryKey().getValue().toString() : "minecraft:overworld");
		portalTimeField.setText(Integer.toString(PortalDefinition.DEFAULT_OPEN_SECONDS));
		portalItemsField.setText(String.join(", ", PortalDefinition.DEFAULT_ITEMS));
	}

	private static Optional<PortalDefinition> findSelectedPortal() {
		if (selectedPortalId.isEmpty()) {
			return Optional.empty();
		}
		return findSelectedDungeon().flatMap(dungeon -> dungeon.getPortal(selectedPortalId));
	}

	private BlockPos[] portalFormCorners() {
		try {
			int[] coords = new int[6];
			for (int i = 0; i < 6; i++) {
				coords[i] = Integer.parseInt(portalCornerFields[i].getText().trim());
			}
			return new BlockPos[] { new BlockPos(coords[0], coords[1], coords[2]), new BlockPos(coords[3], coords[4], coords[5]) };
		} catch (NumberFormatException exception) {
			return null;
		}
	}

	private void updatePortalWidgetStates(boolean portalsSection) {
		for (FlatButton button : portalViewButtons) {
			button.visible = portalsSection;
		}
		for (TextFieldWidget field : portalViewFields) {
			field.setVisible(portalsSection);
		}
		portalItemsField.setSuggestion(portalItemsField.getText().isEmpty()
			? Text.translatable(KEY + "portal.items_none").getString() : null);
		Optional<PortalDefinition> portal = findSelectedPortal();
		savePortalButton.setMessage(Text.translatable(KEY + (portal.isPresent() ? "portal.save" : "portal.add")));
		openPortalButton.active = portal.isPresent() && !portal.get().isOpen();
		closePortalButton.active = portal.isPresent();
		removePortalButton.active = portal.isPresent();
		removePortalButton.setStyle(confirmPortalDelete ? FlatButton.Style.DANGER : FlatButton.Style.NORMAL);
		removePortalButton.setMessage(Text.translatable(KEY + (confirmPortalDelete ? "confirm" : "portal.remove")));
	}

	private void renderPortalForm(DrawContext context) {
		int row = contentY + 2;
		label(context, "portal.id", formX, row);
		label(context, "portal.corner1", formX, row + ROW_STEP);
		label(context, "portal.corner2", formX, row + 2 * ROW_STEP);
		label(context, "portal.destination", formX, row + 3 * ROW_STEP);
		label(context, "portal.dimension", formX, row + 4 * ROW_STEP);
		Text timeLabel = Text.translatable(KEY + "portal.time");
		context.drawText(textRenderer, timeLabel, portalTimeField.getX() - 4 - textRenderer.getWidth(timeLabel) - 2,
			row + 4 * ROW_STEP, UiTheme.TEXT_DIM, false);
		context.drawText(textRenderer, Text.literal("s"), portalTimeField.getX() + portalTimeField.getWidth() + 6,
			row + 4 * ROW_STEP, UiTheme.TEXT_DIM, false);
		label(context, "portal.items", formX, row + 5 * ROW_STEP);

		int infoY = portalButtonsBottom + 6;
		if (infoY + 9 > bodyBottom - 2) {
			return;
		}
		Text info = findSelectedPortal().<Text>map(portal -> {
			if (!portal.isOpen()) {
				return Text.translatable(KEY + "portal.info_closed", portal.getClientFilled(), portal.getRequiredItems().size());
			}
			return portal.getClientRemaining() > 0
				? Text.translatable(KEY + "portal.info_open", humanDuration(portal.getClientRemaining()))
				: Text.translatable(KEY + "portal.info_open_forever");
		}).orElse(Text.translatable(KEY + "portal.hint"));
		UiTheme.drawTrimmed(context, textRenderer, info, formX, infoY, formWidth, UiTheme.TEXT_DIM);
	}


	private FlatButton mineButton(int x, int y, int width, String key, Runnable action, FlatButton.Style style) {
		FlatButton button = addDrawableChild(new FlatButton(x, y, width, FIELD_HEIGHT, Text.translatable(KEY + key),
			pressed -> action.run(), style));
		mineViewButtons.add(button);
		return button;
	}

	private TextFieldWidget mineField(int x, int y, int width, int maxLength) {
		TextFieldWidget field = field(x, y, width, maxLength);
		mineViewFields.add(field);
		return field;
	}

	/** Camp form: same layout as the mine form. The camp tree on its left is built in initSpawnView. */
	private void initCampView() {
		int fieldX = formX + labelWidth;
		int fieldWidth = formWidth - labelWidth;
		int row = contentY - 2;
		campIdField = campField(fieldX, row, fieldWidth, 32);
		int hereWidth = 40;
		int coordWidth = (fieldWidth - hereWidth - 12) / 3;
		for (int corner = 0; corner < 2; corner++) {
			row += ROW_STEP;
			int base = corner * 3;
			for (int axis = 0; axis < 3; axis++) {
				campCornerFields[base + axis] = campField(fieldX + axis * (coordWidth + 4), row, coordWidth, 16);
			}
			FlatButton here = addDrawableChild(new FlatButton(fieldX + fieldWidth - hereWidth, row, hereWidth, FIELD_HEIGHT,
				Text.translatable(KEY + "here"), button -> fillWithPlayerPosition(campCornerFields[base],
					campCornerFields[base + 1], campCornerFields[base + 2], false), FlatButton.Style.NORMAL));
			campViewButtons.add(here);
		}
		row += ROW_STEP;
		campCooldownField = campField(fieldX, row, 56, 8);
		int typeWidth = Math.min(84, Math.max(40, fieldWidth - 56 - 40));
		campTypeButton = addDrawableChild(new FlatButton(fieldX + fieldWidth - typeWidth, row, typeWidth, FIELD_HEIGHT,
			campTypeText(campFormType), button -> toggleCampFormType(), FlatButton.Style.NORMAL));
		campViewButtons.add(campTypeButton);
		row += ROW_STEP;
		campLootField = campField(fieldX, row, fieldWidth, 256);
		lootDropdown = new SuggestionDropdown<LootOption>(campLootField, FIELD_HEIGHT, () -> bodyBottom, () -> true,
			this::computeLootSuggestions,
			option -> lootName(option.id()),
			option -> option.id() == null ? "" : option.id().getPath().replaceFirst("^chests/", ""),
			(option, text) -> lootName(option.id()).getString().equalsIgnoreCase(text)
				|| (option.id() != null && option.id().toString().equals(text)),
			option -> campLootField.setText(lootName(option.id()).getString()));
		row += ROW_STEP + 2;

		int buttonWidth = (formWidth - 8) / 3;
		saveCampButton = campButton(formX, row, buttonWidth, "camp.add", this::sendCampUpdate, FlatButton.Style.PRIMARY);
		resetCampButton = campButton(formX + buttonWidth + 4, row, buttonWidth, "camp.reset",
			() -> sendSelectedCampAction("reset_camp"), FlatButton.Style.NORMAL);
		toggleCampButton = campButton(formX + 2 * (buttonWidth + 4), row, buttonWidth, "camp.pause",
			() -> sendSelectedCampAction("toggle_camp"), FlatButton.Style.NORMAL);
		row += ROW_STEP;
		removeCampButton = campButton(formX, row, buttonWidth, "camp.remove", () -> {
			if (selectedCampId.isEmpty()) {
				return;
			}
			if (confirmCampDelete) {
				sendSelectedCampAction("remove_camp");
				selectedCampId = "";
				clearCampFields();
				resetConfirmations();
			} else {
				confirmCampDelete = true;
				setLocalStatus(Text.translatable(KEY + "confirm.remove_camp"), StatusKind.NEUTRAL);
			}
		}, FlatButton.Style.NORMAL);
		campButtonsBottom = row + FIELD_HEIGHT;
	}

	// ------------------------------------------------------------------ camp tree (phase 37)

	/** Rows of the camp tree: "No camp" first, then every camp; an expanded group lists its spawns and "+ Spawn". */
	private List<CampTreeRow> campTreeRows(DungeonDefinition dungeon) {
		List<CampTreeRow> rows = new ArrayList<>();
		addCampTreeGroup(rows, dungeon, "");
		for (CampDefinition camp : dungeon.getCamps()) {
			addCampTreeGroup(rows, dungeon, camp.getId());
		}
		return rows;
	}

	private static void addCampTreeGroup(List<CampTreeRow> rows, DungeonDefinition dungeon, String campId) {
		rows.add(new CampTreeRow(CampTreeRow.Kind.GROUP, campId, ""));
		if (!expandedCamps.contains(groupKey(campId))) {
			return;
		}
		for (SpawnDefinition spawn : groupSpawns(dungeon, campId)) {
			rows.add(new CampTreeRow(CampTreeRow.Kind.SPAWN, campId, spawn.getId()));
		}
		rows.add(new CampTreeRow(CampTreeRow.Kind.ADD_SPAWN, campId, ""));
	}

	private static String groupKey(String campId) {
		return campId == null ? "" : campId.toLowerCase(Locale.ROOT);
	}

	/** Spawns of a group: those of the camp or, for "", those without a camp (or whose camp no longer exists). */
	private static List<SpawnDefinition> groupSpawns(DungeonDefinition dungeon, String campId) {
		if (!campId.isEmpty()) {
			return dungeon.getCampSpawns(campId);
		}
		return dungeon.getSpawns().stream()
			.filter(spawn -> !spawn.hasCamp() || dungeon.getCamp(spawn.getCamp()).isEmpty())
			.toList();
	}

	/** Group of the tree a spawn is listed in (lower-case camp ID, "" = no camp). */
	private static String spawnGroupKey(DungeonDefinition dungeon, SpawnDefinition spawn) {
		return spawn.hasCamp() && dungeon.getCamp(spawn.getCamp()).isPresent() ? groupKey(spawn.getCamp()) : "";
	}

	private void renderCampTreeRow(DrawContext context, CampTreeRow row, int rowX, int rowY, int rowWidth,
			boolean selected, boolean hovered) {
		Optional<DungeonDefinition> dungeon = findSelectedDungeon();
		if (dungeon.isEmpty()) {
			return;
		}
		switch (row.kind()) {
			case GROUP -> renderCampTreeGroup(context, dungeon.get(), row.campId(), rowX, rowY, rowWidth, selected);
			case SPAWN -> dungeon.get().getSpawn(row.spawnId()).ifPresent(spawn ->
				renderCampTreeSpawn(context, spawn, rowX + 12, rowY, rowWidth - 12, selected));
			case ADD_SPAWN -> context.drawText(textRenderer, Text.translatable(KEY + "camp.add_spawn"), rowX + 18,
				rowY + 3, selected || hovered ? UiTheme.ACCENT : UiTheme.TEXT_DIM, false);
		}
	}

	private void renderCampTreeGroup(DrawContext context, DungeonDefinition dungeon, String campId, int rowX, int rowY,
			int rowWidth, boolean selected) {
		boolean expanded = expandedCamps.contains(groupKey(campId));
		context.drawText(textRenderer, expanded ? "▾" : "▸", rowX + 3, rowY + 3, UiTheme.TEXT_DIM, false);
		String count = Integer.toString(groupSpawns(dungeon, campId).size());
		int countWidth = textRenderer.getWidth(count);
		context.drawText(textRenderer, count, rowX + rowWidth - countWidth - 4, rowY + 3, UiTheme.TEXT_DIM, false);
		Optional<CampDefinition> found = dungeon.getCamp(campId);
		if (found.isEmpty()) {
			// "No camp": the spawns that do not belong to any camp
			UiTheme.drawTrimmed(context, textRenderer, Text.translatable(KEY + "camp.standalone"), rowX + 12, rowY + 3,
				rowWidth - 20 - countWidth, UiTheme.TEXT_DIM);
			return;
		}
		CampDefinition camp = found.get();
		CampDefinition.Status status = camp.getSummaryStatus();
		context.drawText(textRenderer, status == CampDefinition.Status.PAUSED ? "○" : "●", rowX + 12, rowY + 3,
			campStatusColor(status), false);
		int tagWidth = 0;
		if (camp.isBossZone()) {
			// Boss zone: purple tag before the spawn count
			Text tag = Text.translatable(KEY + "camp.boss_tag");
			tagWidth = textRenderer.getWidth(tag) + 6;
			context.drawText(textRenderer, tag, rowX + rowWidth - countWidth - 4 - tagWidth, rowY + 3, BOSS_TAG_COLOR,
				false);
		}
		UiTheme.drawTrimmed(context, textRenderer, Text.literal(camp.getId()), rowX + 22, rowY + 3,
			rowWidth - 30 - countWidth - tagWidth,
			camp.isEnabled() ? (selected ? UiTheme.TEXT : 0xFFC8CBD2) : UiTheme.TEXT_DISABLED);
	}

	/** A spawn row of the tree: same marks as the old spawn list (the camp is already given by the group). */
	private void renderCampTreeSpawn(DrawContext context, SpawnDefinition spawn, int rowX, int rowY, int rowWidth,
			boolean selected) {
		boolean enabled = spawn.isEnabled();
		context.drawText(textRenderer, enabled ? "●" : "○", rowX + 6, rowY + 3,
			enabled ? UiTheme.SUCCESS : UiTheme.TEXT_DISABLED, false);
		int statsMarker = spawn.hasCustomStats() ? 10 : 0;
		int routeMarker = spawn.hasRoute() ? 10 : 0;
		UiTheme.drawTrimmed(context, textRenderer, Text.literal(spawn.getId()), rowX + 16, rowY + 3,
			rowWidth - 20 - statsMarker - routeMarker,
			enabled ? (selected ? UiTheme.TEXT : 0xFFC8CBD2) : UiTheme.TEXT_DISABLED);
		if (statsMarker > 0) {
			// Spawn with custom stats
			context.drawText(textRenderer, "✦", rowX + rowWidth - 10, rowY + 3,
				enabled ? UiTheme.ACCENT : UiTheme.TEXT_DISABLED, false);
		}
		if (routeMarker > 0) {
			// Spawn whose mobs patrol a route
			context.drawText(textRenderer, "⇄", rowX + rowWidth - 10 - statsMarker, rowY + 3,
				enabled ? UiTheme.TEXT_DIM : UiTheme.TEXT_DISABLED, false);
		}
	}

	private boolean isCampTreeRowSelected(CampTreeRow row) {
		return switch (row.kind()) {
			case GROUP -> section == Section.CAMPS && !row.campId().isEmpty()
				&& row.campId().equalsIgnoreCase(selectedCampId);
			case SPAWN -> section == Section.SPAWNS && row.spawnId().equalsIgnoreCase(selectedSpawnId);
			case ADD_SPAWN -> section == Section.SPAWNS && selectedSpawnId.isEmpty()
				&& groupKey(row.campId()).equals(newSpawnGroup);
		};
	}

	/**
	 * A click on the tree. A camp opens its form and shows its spawns (clicking it again folds them); "No camp" only
	 * folds or unfolds; a spawn opens its form; "+ Spawn" opens an empty spawn form already in that camp.
	 */
	private void selectCampTreeRow(CampTreeRow row) {
		Optional<DungeonDefinition> dungeon = findSelectedDungeon();
		if (dungeon.isEmpty()) {
			return;
		}
		resetConfirmations();
		setFocused(null);
		String key = groupKey(row.campId());
		switch (row.kind()) {
			case GROUP -> {
				Optional<CampDefinition> camp = dungeon.get().getCamp(row.campId());
				boolean alreadySelected = section == Section.CAMPS && row.campId().equalsIgnoreCase(selectedCampId);
				if (camp.isEmpty() || alreadySelected) {
					if (!expandedCamps.remove(key)) {
						expandedCamps.add(key);
					}
					return;
				}
				section = Section.CAMPS;
				selectedCampId = camp.get().getId();
				populateCampFields(camp.get());
				expandedCamps.add(key);
			}
			case SPAWN -> dungeon.get().getSpawn(row.spawnId()).ifPresent(spawn -> {
				section = Section.SPAWNS;
				selectedSpawnId = spawn.getId();
				newSpawnGroup = null;
				populateSpawnFields(spawn);
			});
			case ADD_SPAWN -> {
				section = Section.SPAWNS;
				selectedSpawnId = "";
				newSpawnGroup = key;
				clearSpawnFields();
				spawnCampField.setText(row.campId());
				setFocused(spawnIdField);
			}
		}
	}

	private FlatButton campButton(int x, int y, int width, String key, Runnable action, FlatButton.Style style) {
		FlatButton button = addDrawableChild(new FlatButton(x, y, width, FIELD_HEIGHT, Text.translatable(KEY + key),
			pressed -> action.run(), style));
		campViewButtons.add(button);
		return button;
	}

	private TextFieldWidget campField(int x, int y, int width, int maxLength) {
		TextFieldWidget field = field(x, y, width, maxLength);
		campViewFields.add(field);
		return field;
	}

	// ------------------------------------------------------------------ patrol routes (phase 24)

	/**
	 * Route form: ID and mode, the list of points, the fields of the selected point and the point tools. Every edit
	 * changes the static draft; Add / Save sends the whole route.
	 */
	private void initRouteView() {
		routeList = new ScrollList<>(
			(context, route, rowX, rowY, rowWidth, selected, hovered) -> {
				context.drawText(textRenderer, route.isLoop() ? "↻" : "⇄", rowX + 5, rowY + 3, UiTheme.ACCENT, false);
				int users = findSelectedDungeon().map(dungeon -> dungeon.getRouteSpawns(route.getId()).size()).orElse(0);
				String count = route.getPoints().size() + " · " + users;
				int countWidth = textRenderer.getWidth(count);
				UiTheme.drawTrimmed(context, textRenderer, Text.literal(route.getId()), rowX + 16, rowY + 3,
					rowWidth - 24 - countWidth, selected ? UiTheme.TEXT : 0xFFC8CBD2);
				context.drawText(textRenderer, count, rowX + rowWidth - countWidth - 4, rowY + 3, UiTheme.TEXT_DIM, false);
			},
			route -> route.getId().equalsIgnoreCase(selectedRouteId),
			route -> {
				selectedRouteId = route.getId();
				resetConfirmations();
				loadRouteDraft(route);
				loadRouteDraftIntoFields();
				pointList.resetScroll();
				setFocused(null);
			},
			Text.translatable(KEY + "no_routes"));
		routeList.setBounds(spawnListX, listTop(), spawnListWidth, bodyBottom - PAD - listTop());

		int fieldX = formX + labelWidth;
		int fieldWidth = formWidth - labelWidth;
		int row = contentY - 2;
		int modeWidth = Math.min(90, Math.max(50, fieldWidth / 3));
		routeIdField = routeField(fieldX, row, fieldWidth - modeWidth - 4, 32);
		routeIdField.setChangedListener(text -> routeDraftId = text);
		routeModeButton = routeButton(fieldX + fieldWidth - modeWidth, row, modeWidth, routeModeText(routeDraftMode),
			() -> {
				routeDraftMode = routeDraftMode == PatrolRoute.Mode.LOOP ? PatrolRoute.Mode.PING_PONG : PatrolRoute.Mode.LOOP;
				routeModeButton.setMessage(routeModeText(routeDraftMode));
			}, FlatButton.Style.NORMAL);

		// Space under the point list: point fields, point tools, Add/Remove and one info line.
		row += ROW_STEP;
		pointListTop = row;
		int reserved = 3 * ROW_STEP + 2 + 14;
		int listHeight = Math.max(3 * ScrollList.ROW_HEIGHT, bodyBottom - PAD - reserved - pointListTop);
		pointList = new ScrollList<>(
			(context, index, rowX, rowY, rowWidth, selected, hovered) -> {
				if (index >= routeDraft.size()) {
					return;
				}
				PatrolPoint point = routeDraft.get(index);
				boolean tooFar = isSegmentTooLong(index);
				String number = (index + 1) + ".";
				context.drawText(textRenderer, number, rowX + 4, rowY + 3, UiTheme.TEXT_DIM, false);
				String pause = point.getPauseTicks() > 0 ? "⏸ " + format(point.getPauseTicks() / 20.0D) + " s" : "";
				int pauseWidth = textRenderer.getWidth(pause);
				Text coords = Text.literal(format(point.getX()) + ", " + format(point.getY()) + ", " + format(point.getZ()));
				UiTheme.drawTrimmed(context, textRenderer, coords, rowX + 22, rowY + 3, rowWidth - 30 - pauseWidth,
					tooFar ? UiTheme.ERROR : (selected ? UiTheme.TEXT : 0xFFC8CBD2));
				if (!pause.isEmpty()) {
					context.drawText(textRenderer, pause, rowX + rowWidth - pauseWidth - 4, rowY + 3, UiTheme.ACCENT, false);
				}
			},
			index -> index == routeDraftIndex,
			index -> {
				routeDraftIndex = index;
				loadPointFields();
				setFocused(null);
			},
			Text.translatable(KEY + "route.no_points"));
		pointList.setBounds(fieldX, pointListTop, fieldWidth, listHeight);

		row = pointListTop + listHeight + 6;
		pointFieldsRow = row;
		int pauseWidth = 40;
		int coordWidth = (fieldWidth - pauseWidth - 3 * 4 - 12) / 3;
		for (int axis = 0; axis < 3; axis++) {
			routePointFields[axis] = routeField(fieldX + axis * (coordWidth + 4), row, coordWidth, 16);
		}
		routePointFields[3] = routeField(fieldX + fieldWidth - pauseWidth, row, pauseWidth, 6);
		for (TextFieldWidget field : routePointFields) {
			field.setChangedListener(text -> applyPointFields());
		}

		row += ROW_STEP;
		int toolWidth = (formWidth - 12) / 4;
		addPointButton = routeButton(formX, row, toolWidth, Text.translatable(KEY + "route.add_point"),
			this::addPointAtPlayer, FlatButton.Style.NORMAL);
		movePointUpButton = routeButton(formX + toolWidth + 4, row, toolWidth, Text.translatable(KEY + "route.up"),
			() -> movePoint(-1), FlatButton.Style.NORMAL);
		movePointDownButton = routeButton(formX + 2 * (toolWidth + 4), row, toolWidth, Text.translatable(KEY + "route.down"),
			() -> movePoint(1), FlatButton.Style.NORMAL);
		removePointButton = routeButton(formX + 3 * (toolWidth + 4), row, toolWidth,
			Text.translatable(KEY + "route.remove_point"), this::removePoint, FlatButton.Style.NORMAL);

		row += ROW_STEP + 2;
		int buttonWidth = (formWidth - 8) / 3;
		saveRouteButton = routeButton(formX, row, buttonWidth, Text.translatable(KEY + "route.add"), this::sendRouteUpdate,
			FlatButton.Style.PRIMARY);
		removeRouteButton = routeButton(formX + buttonWidth + 4, row, buttonWidth, Text.translatable(KEY + "route.remove"),
			() -> {
				if (selectedRouteId.isEmpty() || selectedDungeonName.isEmpty()) {
					return;
				}
				if (confirmRouteDelete) {
					DungeonClientNetworking.sendRouteAction("remove_route", selectedDungeonName, selectedRouteId, "",
						PatrolRoute.Mode.PING_PONG, List.of());
					selectedRouteId = "";
					clearRouteDraft();
					loadRouteDraftIntoFields();
					resetConfirmations();
				} else {
					confirmRouteDelete = true;
					setLocalStatus(Text.translatable(KEY + "confirm.remove_route"), StatusKind.NEUTRAL);
				}
			}, FlatButton.Style.NORMAL);
		routeButtonsBottom = row + FIELD_HEIGHT;
	}

	private FlatButton routeButton(int x, int y, int width, Text text, Runnable action, FlatButton.Style style) {
		FlatButton button = addDrawableChild(new FlatButton(x, y, width, FIELD_HEIGHT, text, pressed -> action.run(), style));
		routeViewButtons.add(button);
		return button;
	}

	private TextFieldWidget routeField(int x, int y, int width, int maxLength) {
		TextFieldWidget field = field(x, y, width, maxLength);
		routeViewFields.add(field);
		return field;
	}

	private static Text routeModeText(PatrolRoute.Mode mode) {
		return Text.translatable(KEY + (mode == PatrolRoute.Mode.LOOP ? "route.mode.loop" : "route.mode.ping_pong"));
	}

	private static void clearRouteDraft() {
		routeDraft.clear();
		routeDraftIndex = -1;
		routeDraftMode = PatrolRoute.Mode.PING_PONG;
		routeDraftId = "";
	}

	private static void loadRouteDraft(PatrolRoute route) {
		routeDraft.clear();
		for (PatrolPoint point : route.getPoints()) {
			routeDraft.add(point.copy());
		}
		routeDraftIndex = routeDraft.isEmpty() ? -1 : 0;
		routeDraftMode = route.getMode();
		routeDraftId = route.getId();
	}

	/** Fills the ID, the mode and the point fields from the draft. */
	private void loadRouteDraftIntoFields() {
		routeIdField.setText(routeDraftId);
		routeModeButton.setMessage(routeModeText(routeDraftMode));
		loadPointFields();
	}

	private void loadPointFields() {
		loadingPointFields = true;
		try {
			boolean hasPoint = routeDraftIndex >= 0 && routeDraftIndex < routeDraft.size();
			PatrolPoint point = hasPoint ? routeDraft.get(routeDraftIndex) : null;
			routePointFields[0].setText(point == null ? "" : format(point.getX()));
			routePointFields[1].setText(point == null ? "" : format(point.getY()));
			routePointFields[2].setText(point == null ? "" : format(point.getZ()));
			routePointFields[3].setText(point == null ? "" : format(point.getPauseTicks() / 20.0D));
			for (TextFieldWidget field : routePointFields) {
				field.setEditable(hasPoint);
				field.setCursorToStart();
			}
		} finally {
			loadingPointFields = false;
		}
	}

	/** Writes the point fields into the selected point of the draft, when they hold valid numbers. */
	private void applyPointFields() {
		if (loadingPointFields || routeDraftIndex < 0 || routeDraftIndex >= routeDraft.size()) {
			return;
		}
		try {
			double x = parseNumber(routePointFields[0].getText());
			double y = parseNumber(routePointFields[1].getText());
			double z = parseNumber(routePointFields[2].getText());
			String pauseText = routePointFields[3].getText().trim();
			double pause = pauseText.isEmpty() ? 0.0D : parseSeconds(pauseText);
			if (pause < 0.0D || pause > PatrolPoint.MAX_PAUSE_TICKS / 20.0D) {
				return;
			}
			PatrolPoint point = routeDraft.get(routeDraftIndex);
			point.setPosition(x, y, z);
			point.setPauseTicks((int) Math.round(pause * 20.0D));
		} catch (NumberFormatException ignored) {
			// The field turns red; the draft keeps the last valid value.
		}
	}

	private static List<Integer> pointIndices() {
		List<Integer> indices = new ArrayList<>(routeDraft.size());
		for (int i = 0; i < routeDraft.size(); i++) {
			indices.add(i);
		}
		return indices;
	}

	/** Adds the player's position (block centre) after the selected point, or at the end. */
	private void addPointAtPlayer() {
		if (client == null || client.player == null) {
			return;
		}
		if (routeDraft.size() >= PatrolRoute.MAX_POINTS) {
			setLocalStatus(Text.translatable(KEY + "error.route_max_points", PatrolRoute.MAX_POINTS), StatusKind.ERROR);
			return;
		}
		BlockPos position = client.player.getBlockPos();
		PatrolPoint point = new PatrolPoint(position.getX() + 0.5D, position.getY(), position.getZ() + 0.5D, 0);
		int insertAt = routeDraftIndex >= 0 && routeDraftIndex < routeDraft.size() ? routeDraftIndex + 1 : routeDraft.size();
		routeDraft.add(insertAt, point);
		routeDraftIndex = insertAt;
		loadPointFields();
		setLocalStatus(Text.translatable(KEY + "route.point_added", insertAt + 1), StatusKind.NEUTRAL);
	}

	private void movePoint(int offset) {
		int target = routeDraftIndex + offset;
		if (routeDraftIndex < 0 || target < 0 || target >= routeDraft.size()) {
			return;
		}
		PatrolPoint point = routeDraft.remove(routeDraftIndex);
		routeDraft.add(target, point);
		routeDraftIndex = target;
		loadPointFields();
	}

	private void removePoint() {
		if (routeDraftIndex < 0 || routeDraftIndex >= routeDraft.size()) {
			return;
		}
		routeDraft.remove(routeDraftIndex);
		routeDraftIndex = Math.min(routeDraftIndex, routeDraft.size() - 1);
		loadPointFields();
	}

	private void sendRouteUpdate() {
		if (selectedDungeonName.isEmpty()) {
			setLocalStatus(Text.translatable(KEY + "error.select_dungeon"), StatusKind.ERROR);
			return;
		}
		for (TextFieldWidget field : routePointFields) {
			if (isRouteFieldInvalid(field)) {
				setLocalStatus(Text.translatable(KEY + "error.route_numbers"), StatusKind.ERROR);
				return;
			}
		}
		boolean updating = findSelectedRoute().isPresent();
		String routeId = routeIdField.getText().trim();
		DungeonClientNetworking.sendRouteAction(updating ? "update_route" : "add_route", selectedDungeonName, routeId,
			updating ? selectedRouteId : "", routeDraftMode, routeDraft);
		pendingRouteSelection = routeId;
		resetConfirmations();
	}

	/** True when the point is more than the allowed distance from the previous one (the server rejects it). */
	private static boolean isSegmentTooLong(int index) {
		if (index <= 0 || index >= routeDraft.size()) {
			return false;
		}
		PatrolPoint point = routeDraft.get(index);
		PatrolPoint previous = routeDraft.get(index - 1);
		double dx = point.getX() - previous.getX();
		double dy = point.getY() - previous.getY();
		double dz = point.getZ() - previous.getZ();
		return Math.sqrt(dx * dx + dy * dy + dz * dz) > PatrolRoute.MAX_SEGMENT_LENGTH;
	}

	private boolean isRouteFieldInvalid(TextFieldWidget field) {
		if (field == routeIdField) {
			return false;
		}
		String text = field.getText().trim();
		boolean hasPoint = routeDraftIndex >= 0 && routeDraftIndex < routeDraft.size();
		if (text.isEmpty()) {
			// An empty pause is 0; an empty coordinate of the selected point cannot be saved.
			return hasPoint && field != routePointFields[3];
		}
		try {
			double value = parseNumber(text);
			return field == routePointFields[3] && (value < 0.0D || value > PatrolPoint.MAX_PAUSE_TICKS / 20.0D);
		} catch (NumberFormatException exception) {
			return true;
		}
	}

	/** True when the draft has changes that the saved route does not have. */
	private static boolean isRouteDraftDirty() {
		Optional<PatrolRoute> saved = findSelectedRoute();
		if (saved.isEmpty()) {
			return !routeDraft.isEmpty();
		}
		PatrolRoute route = saved.get();
		if (route.getMode() != routeDraftMode || !route.getId().equals(routeDraftId.trim())
				|| route.getPoints().size() != routeDraft.size()) {
			return true;
		}
		for (int i = 0; i < routeDraft.size(); i++) {
			PatrolPoint a = route.getPoints().get(i);
			PatrolPoint b = routeDraft.get(i);
			if (a.getX() != b.getX() || a.getY() != b.getY() || a.getZ() != b.getZ() || a.getPauseTicks() != b.getPauseTicks()) {
				return true;
			}
		}
		return false;
	}

	private void updateRouteWidgetStates(boolean routesSection) {
		for (FlatButton button : routeViewButtons) {
			button.visible = routesSection;
		}
		for (TextFieldWidget field : routeViewFields) {
			field.setVisible(routesSection);
			field.setEditableColor(isRouteFieldInvalid(field) ? UiTheme.ERROR : UiTheme.TEXT);
		}
		boolean hasPoint = routeDraftIndex >= 0 && routeDraftIndex < routeDraft.size();
		movePointUpButton.active = hasPoint && routeDraftIndex > 0;
		movePointDownButton.active = hasPoint && routeDraftIndex < routeDraft.size() - 1;
		removePointButton.active = hasPoint;
		addPointButton.active = routeDraft.size() < PatrolRoute.MAX_POINTS;
		Optional<PatrolRoute> route = findSelectedRoute();
		saveRouteButton.setMessage(Text.translatable(KEY + (route.isPresent() ? "route.save" : "route.add")));
		removeRouteButton.active = route.isPresent();
		removeRouteButton.setStyle(confirmRouteDelete ? FlatButton.Style.DANGER : FlatButton.Style.NORMAL);
		removeRouteButton.setMessage(Text.translatable(KEY + (confirmRouteDelete ? "confirm" : "route.remove")));
		routePointFields[3].setSuggestion(routePointFields[3].getText().isEmpty() && hasPoint ? "0" : null);
		SpawnHighlightRenderer.setRouteDraft(routesSection ? routeDraft : null, routeDraftIndex,
			routeDraftMode == PatrolRoute.Mode.LOOP, selectedRouteId);
	}

	private void renderRouteForm(DrawContext context) {
		label(context, "route.id", formX, contentY + 2);
		label(context, "route.points", formX, pointListTop + 4);
		context.drawText(textRenderer, Text.literal(routeDraft.size() + "/" + PatrolRoute.MAX_POINTS), formX,
			pointListTop + 16, UiTheme.TEXT_DISABLED, false);
		UiTheme.panel(context, formX + labelWidth - 1, pointListTop - 1, formWidth - labelWidth + 2,
			pointFieldsRow - 6 - pointListTop + 2, 0x00000000, UiTheme.BORDER);
		label(context, "route.point", formX, pointFieldsRow + 4);
		TextFieldWidget pauseField = routePointFields[3];
		context.drawText(textRenderer, Text.literal("⏸"), pauseField.getX() - 4 - 10, pointFieldsRow + 4,
			UiTheme.TEXT_DIM, false);

		int infoY = routeButtonsBottom + 6;
		if (infoY + 9 > bodyBottom - 2) {
			return;
		}
		Text info;
		int color = UiTheme.TEXT_DIM;
		boolean tooFar = false;
		for (int i = 1; i < routeDraft.size(); i++) {
			tooFar |= isSegmentTooLong(i);
		}
		if (tooFar) {
			info = Text.translatable(KEY + "route.too_far", (int) PatrolRoute.MAX_SEGMENT_LENGTH);
			color = UiTheme.ERROR;
		} else if (isRouteDraftDirty() && findSelectedRoute().isPresent()) {
			info = Text.translatable(KEY + "route.unsaved");
			color = UiTheme.ACCENT;
		} else if (findSelectedRoute().isPresent()) {
			int users = findSelectedDungeon().map(d -> d.getRouteSpawns(selectedRouteId).size()).orElse(0);
			info = Text.translatable(KEY + (users == 0 ? "route.no_spawns" : "route.info"), users);
		} else {
			info = Text.translatable(KEY + "route.hint");
		}
		UiTheme.drawTrimmed(context, textRenderer, info, formX, infoY, formWidth, color);
	}

	/** True when the spawn's route field names a route that does not exist in the selected dungeon. */
	private boolean isSpawnRouteInvalid() {
		String text = spawnRouteField.getText().trim();
		return !text.isEmpty() && findSelectedDungeon().flatMap(dungeon -> dungeon.getRoute(text)).isEmpty();
	}

	/** "No route" first, then the routes of the dungeon, filtered by the typed text unless it names one. */
	private List<String> computeRouteSuggestions(String text) {
		List<String> all = new ArrayList<>();
		all.add("");
		findSelectedDungeon().ifPresent(dungeon -> {
			for (PatrolRoute route : dungeon.getRoutes()) {
				all.add(route.getId());
			}
		});
		String typed = text.trim().toLowerCase(Locale.ROOT);
		if (typed.isEmpty() || all.stream().anyMatch(id -> id.equalsIgnoreCase(typed))) {
			return all;
		}
		List<String> matches = new ArrayList<>();
		for (String id : all) {
			if (!id.isEmpty() && id.toLowerCase(Locale.ROOT).contains(typed)) {
				matches.add(id);
			}
		}
		return matches;
	}

	/** Top of the left lists (below the two rows of the section switch). */
	private int listTop() {
		return contentY + 2 * TAB_HEIGHT + 4;
	}

	private void initCreateView() {
		int x = detailX + PAD;
		int width = detailWidth - 2 * PAD;
		int valueX = x + 56;
		int buttonWidth = 76;
		int row = contentY;

		createViewButtons.add(addDrawableChild(new FlatButton(x + width - buttonWidth, row, buttonWidth, FIELD_HEIGHT,
			Text.translatable(KEY + "my_position"), button -> DungeonClientNetworking.sendAction("pos1", "", "", "", 0, 0, 0, 0, 0),
			FlatButton.Style.NORMAL)));
		row += ROW_STEP;
		createViewButtons.add(addDrawableChild(new FlatButton(x + width - buttonWidth, row, buttonWidth, FIELD_HEIGHT,
			Text.translatable(KEY + "my_position"), button -> DungeonClientNetworking.sendAction("pos2", "", "", "", 0, 0, 0, 0, 0),
			FlatButton.Style.NORMAL)));
		row += ROW_STEP;

		int smallButton = 36;
		int coordWidth = Math.max(28, Math.min(48, (width - 56 - 3 * smallButton - 24) / 3));
		regionXField = createField(valueX, row, coordWidth, 16);
		regionYField = createField(valueX + coordWidth + 4, row, coordWidth, 16);
		regionZField = createField(valueX + 2 * (coordWidth + 4), row, coordWidth, 16);
		int buttonsX = valueX + 3 * (coordWidth + 4) + 4;
		createViewButtons.add(addDrawableChild(new FlatButton(buttonsX, row, smallButton, FIELD_HEIGHT,
			Text.translatable(KEY + "here"), button -> fillWithPlayerPosition(regionXField, regionYField, regionZField, false),
			FlatButton.Style.NORMAL)));
		createViewButtons.add(addDrawableChild(new FlatButton(buttonsX + smallButton + 4, row, smallButton, FIELD_HEIGHT,
			Text.translatable(KEY + "to_corner1"), button -> sendSelectionCoordinates("pos1_coords"), FlatButton.Style.NORMAL)));
		createViewButtons.add(addDrawableChild(new FlatButton(buttonsX + 2 * (smallButton + 4), row, smallButton, FIELD_HEIGHT,
			Text.translatable(KEY + "to_corner2"), button -> sendSelectionCoordinates("pos2_coords"), FlatButton.Style.NORMAL)));
		row += 2 * ROW_STEP + 6;

		int createWidth = 96;
		dungeonNameField = createField(valueX, row, Math.max(60, width - 56 - createWidth - 4), 32);
		createViewButtons.add(addDrawableChild(new FlatButton(x + width - createWidth, row, createWidth, FIELD_HEIGHT,
			Text.translatable(KEY + "create"), button -> {
				String name = dungeonNameField.getText().trim();
				pendingDungeonSelection = name;
				DungeonClientNetworking.sendAction("create", name, "", "", 0, 0, 0, 0, 0);
			}, FlatButton.Style.PRIMARY)));
	}

	/** Creates a text field without the vanilla background; its frame is drawn by {@link #drawFieldFrames}. */
	private TextFieldWidget field(int frameX, int frameY, int frameWidth, int maxLength) {
		TextFieldWidget field = new TextFieldWidget(textRenderer, frameX + 4, frameY + 4, frameWidth - 8, FIELD_HEIGHT - 6, Text.empty());
		field.setDrawsBackground(false);
		field.setMaxLength(maxLength);
		field.setEditableColor(UiTheme.TEXT);
		addDrawableChild(field);
		framedFields.add(field);
		return field;
	}

	private TextFieldWidget spawnField(int x, int y, int width, int maxLength) {
		TextFieldWidget field = field(x, y, width, maxLength);
		spawnViewFields.add(field);
		return field;
	}

	private TextFieldWidget generalField(int x, int y, int width, int maxLength) {
		TextFieldWidget field = spawnField(x, y, width, maxLength);
		generalTabFields.add(field);
		return field;
	}

	private TextFieldWidget createField(int x, int y, int width, int maxLength) {
		TextFieldWidget field = field(x, y, width, maxLength);
		createViewFields.add(field);
		return field;
	}

	@Override
	public void resize(MinecraftClient client, int width, int height) {
		// init() rebuilds every widget; keep what the user was typing.
		Map<Integer, String> texts = new LinkedHashMap<>();
		for (int i = 0; i < framedFields.size(); i++) {
			texts.put(i, framedFields.get(i).getText());
		}
		super.resize(client, width, height);
		for (int i = 0; i < framedFields.size() && texts.containsKey(i); i++) {
			framedFields.get(i).setText(texts.get(i));
		}
	}

	// ------------------------------------------------------------------ actions

	private void sendSpawnUpdate() {
		if (selectedDungeonName.isEmpty()) {
			setLocalStatus(Text.translatable(KEY + "error.select_dungeon"), StatusKind.ERROR);
			return;
		}
		try {
			double x = Double.parseDouble(spawnXField.getText().trim());
			double y = Double.parseDouble(spawnYField.getText().trim());
			double z = Double.parseDouble(spawnZField.getText().trim());
			// The GUI works in seconds; the protocol and the save file keep ticks (1 s = 20 ticks).
			int interval = (int) Math.min(Integer.MAX_VALUE, Math.round(parseSeconds(intervalField.getText()) * 20.0D));
			int amount = Integer.parseInt(amountField.getText().trim());
			SpawnStats stats;
			try {
				// Non-dungeonmanager entities never carry stats: saving drops any stats left in the fields.
				stats = isModEntitySelected() ? readStatFields() : new SpawnStats();
			} catch (NumberFormatException exception) {
				formTab = FormTab.STATS;
				setLocalStatus(Text.translatable(KEY + "error.stats_numbers"), StatusKind.ERROR);
				return;
			}
			boolean updating = findSelectedSpawn().isPresent();
			String spawnId = spawnIdField.getText().trim();
			DungeonClientNetworking.sendAction(updating ? "update_spawn" : "add_spawn", selectedDungeonName, spawnId,
				entityIdField.getText().trim(), updating ? selectedSpawnId : "", spawnCampField.getText().trim(),
				spawnRouteField.getText().trim(), x, y, z, interval, amount, stats);
			pendingSpawnSelection = spawnId;
			resetConfirmations();
		} catch (NumberFormatException exception) {
			formTab = FormTab.GENERAL;
			setLocalStatus(Text.translatable(KEY + "error.spawn_numbers"), StatusKind.ERROR);
		}
	}

	private void sendMineUpdate() {
		if (selectedDungeonName.isEmpty()) {
			setLocalStatus(Text.translatable(KEY + "error.select_dungeon"), StatusKind.ERROR);
			return;
		}
		try {
			int[] coords = new int[6];
			for (int i = 0; i < 6; i++) {
				coords[i] = Integer.parseInt(mineCornerFields[i].getText().trim());
			}
			int interval = (int) Math.min(Integer.MAX_VALUE, Math.round(parseSeconds(mineIntervalField.getText()) * 20.0D));
			boolean updating = findSelectedMine().isPresent();
			String mineId = mineIdField.getText().trim();
			DungeonClientNetworking.sendMineAction(updating ? "update_mine" : "add_mine", selectedDungeonName, mineId,
				updating ? selectedMineId : "", mineFillerField.getText().trim(), mineExtraField.getText().trim(),
				new BlockPos(coords[0], coords[1], coords[2]), new BlockPos(coords[3], coords[4], coords[5]), interval);
			pendingMineSelection = mineId;
			resetConfirmations();
		} catch (NumberFormatException exception) {
			setLocalStatus(Text.translatable(KEY + "error.mine_numbers"), StatusKind.ERROR);
		}
	}

	/** Capture, regenerate, pause/resume or remove the selected mine (the server only needs its ID). */
	private void sendSelectedMineAction(String action) {
		if (selectedDungeonName.isEmpty() || selectedMineId.isEmpty()) {
			return;
		}
		DungeonClientNetworking.sendMineAction(action, selectedDungeonName, selectedMineId, "", "", "",
			BlockPos.ORIGIN, BlockPos.ORIGIN, 0);
	}

	private void sendCampUpdate() {
		if (selectedDungeonName.isEmpty()) {
			setLocalStatus(Text.translatable(KEY + "error.select_dungeon"), StatusKind.ERROR);
			return;
		}
		BlockPos[] corners = campFormCorners();
		try {
			if (corners == null) {
				throw new NumberFormatException("Incomplete corners");
			}
			int cooldown = (int) Math.min(Integer.MAX_VALUE, Math.round(parseSeconds(campCooldownField.getText()) * 20.0D));
			boolean updating = findSelectedCamp().isPresent();
			String campId = campIdField.getText().trim();
			DungeonClientNetworking.sendCampAction(updating ? "update_camp" : "add_camp", selectedDungeonName, campId,
				updating ? selectedCampId : "", corners[0], corners[1], cooldown, resolveLootTable(),
				campFormType);
			pendingCampSelection = campId;
			resetConfirmations();
		} catch (NumberFormatException exception) {
			setLocalStatus(Text.translatable(KEY + "error.camp_numbers"), StatusKind.ERROR);
		}
	}

	/** Reset, pause/resume or remove the selected camp (the server only needs its ID). */
	private void sendSelectedCampAction(String action) {
		if (selectedDungeonName.isEmpty() || selectedCampId.isEmpty()) {
			return;
		}
		DungeonClientNetworking.sendCampAction(action, selectedDungeonName, selectedCampId, "", BlockPos.ORIGIN,
			BlockPos.ORIGIN, 0, "", CampDefinition.Type.CAMP);
	}

	/** Camp ↔ boss zone. The loot field follows the type while it still holds the other type's default table. */
	private void toggleCampFormType() {
		CampDefinition.Type previous = campFormType;
		setCampFormType(previous == CampDefinition.Type.BOSS ? CampDefinition.Type.CAMP : CampDefinition.Type.BOSS);
		if (resolveLootTable().equals(previous.defaultLootTable())) {
			setLootField(campFormType.defaultLootTable());
		}
	}

	private void setCampFormType(CampDefinition.Type type) {
		campFormType = type == null ? CampDefinition.Type.CAMP : type;
		campTypeButton.setMessage(campTypeText(campFormType));
	}

	private static Text campTypeText(CampDefinition.Type type) {
		return Text.translatable(KEY + (type == CampDefinition.Type.BOSS ? "camp.type.boss" : "camp.type.camp"));
	}

	private void populateCampFields(CampDefinition camp) {
		setCampFormType(camp.getType());
		campIdField.setText(camp.getId());
		int[] values = { camp.getMinX(), camp.getMinY(), camp.getMinZ(), camp.getMaxX(), camp.getMaxY(), camp.getMaxZ() };
		for (int i = 0; i < 6; i++) {
			campCornerFields[i].setText(Integer.toString(values[i]));
		}
		campCooldownField.setText(format(camp.getCooldownTicks() / 20.0D));
		setLootField(camp.getLootTable());
	}

	private void clearCampFields() {
		campIdField.setText("");
		for (TextFieldWidget field : campCornerFields) {
			field.setText("");
		}
		campCooldownField.setText(format(CampDefinition.DEFAULT_COOLDOWN_TICKS / 20.0D));
		setCampFormType(CampDefinition.Type.CAMP);
		setLootField(CampDefinition.DEFAULT_LOOT_TABLE);
	}

	/** True when a camp field holds a value the server would reject for sure. */
	private boolean isCampFieldInvalid(TextFieldWidget field) {
		String text = field.getText().trim();
		if (text.isEmpty()) {
			return false;
		}
		if (field == campLootField) {
			String lootTable = resolveLootTable();
			return !lootTable.isEmpty() && Identifier.tryParse(lootTable) == null;
		}
		try {
			if (field == campCooldownField) {
				double seconds = parseSeconds(text);
				return seconds < 1.0D || seconds > 86_400.0D;
			}
			for (TextFieldWidget corner : campCornerFields) {
				if (corner == field) {
					Integer.parseInt(text);
				}
			}
			return false;
		} catch (NumberFormatException exception) {
			return true;
		}
	}

	/** Corners typed in the camp form, or null while they are incomplete. */
	private BlockPos[] campFormCorners() {
		try {
			int[] coords = new int[6];
			for (int i = 0; i < 6; i++) {
				coords[i] = Integer.parseInt(campCornerFields[i].getText().trim());
			}
			return new BlockPos[] { new BlockPos(coords[0], coords[1], coords[2]), new BlockPos(coords[3], coords[4], coords[5]) };
		} catch (NumberFormatException exception) {
			return null;
		}
	}

	/** True when the spawn's camp field names a camp that does not exist in the selected dungeon. */
	private boolean isSpawnCampInvalid() {
		String text = spawnCampField.getText().trim();
		return !text.isEmpty() && findSelectedDungeon().flatMap(dungeon -> dungeon.getCamp(text)).isEmpty();
	}

	private static int campStatusColor(CampDefinition.Status status) {
		return switch (status) {
			case ACTIVE -> UiTheme.ERROR;
			case WAITING, READY -> UiTheme.SUCCESS;
			case PAUSED -> UiTheme.TEXT_DISABLED;
		};
	}

	/** "activo · 12 vivos", "limpio · reinicio en 23 min"… */
	private static Text campStatusText(CampDefinition camp) {
		return switch (camp.getSummaryStatus()) {
			case ACTIVE -> Text.translatable(KEY + "camp.status.active", camp.getSummaryAlive());
			case WAITING -> {
				long seconds = Math.max(1L, (camp.getRemainingMillis(System.currentTimeMillis()) + 999L) / 1000L);
				yield Text.translatable(KEY + "camp.status.waiting", humanDuration(seconds));
			}
			case READY -> Text.translatable(KEY + "camp.status.ready");
			case PAUSED -> Text.translatable(KEY + "camp.status.paused");
		};
	}

	private void populateMineFields(MineDefinition mine) {
		mineIdField.setText(mine.getId());
		int[] values = { mine.getMinX(), mine.getMinY(), mine.getMinZ(), mine.getMaxX(), mine.getMaxY(), mine.getMaxZ() };
		for (int i = 0; i < 6; i++) {
			mineCornerFields[i].setText(Integer.toString(values[i]));
		}
		mineIntervalField.setText(format(mine.getIntervalTicks() / 20.0D));
		mineFillerField.setText(mine.getFiller());
		mineExtraField.setText(String.join(", ", mine.getExtraBlocks()));
	}

	private void clearMineFields() {
		mineIdField.setText("");
		for (TextFieldWidget field : mineCornerFields) {
			field.setText("");
		}
		mineIntervalField.setText(format(MineDefinition.DEFAULT_INTERVAL_TICKS / 20.0D));
		mineFillerField.setText("");
		mineExtraField.setText("");
	}

	/** True when a mine field holds a value the server would reject for sure (non-numeric coordinates or interval). */
	private boolean isMineFieldInvalid(TextFieldWidget field) {
		String text = field.getText().trim();
		if (text.isEmpty()) {
			return false;
		}
		try {
			if (field == mineIntervalField) {
				double seconds = parseSeconds(text);
				return seconds < 1.0D || seconds > 86_400.0D;
			}
			for (TextFieldWidget corner : mineCornerFields) {
				if (corner == field) {
					Integer.parseInt(text);
				}
			}
			return false;
		} catch (NumberFormatException exception) {
			return true;
		}
	}

	/** Corners typed in the mine form, or null while they are incomplete. */
	private BlockPos[] mineFormCorners() {
		try {
			int[] coords = new int[6];
			for (int i = 0; i < 6; i++) {
				coords[i] = Integer.parseInt(mineCornerFields[i].getText().trim());
			}
			return new BlockPos[] { new BlockPos(coords[0], coords[1], coords[2]), new BlockPos(coords[3], coords[4], coords[5]) };
		} catch (NumberFormatException exception) {
			return null;
		}
	}

	/** Builds the overrides from the Stats tab; empty fields stay null (= base value). */
	private SpawnStats readStatFields() {
		SpawnStats stats = new SpawnStats();
		for (Map.Entry<SpawnStats.Stat, TextFieldWidget> entry : statFields.entrySet()) {
			String text = entry.getValue().getText().trim();
			if (!text.isEmpty()) {
				stats.set(entry.getKey(), parseNumber(text));
			}
		}
		stats.setCustomName(customNameField.getText());
		return stats;
	}

	private void sendSelectionCoordinates(String action) {
		try {
			double x = Double.parseDouble(regionXField.getText().trim());
			double y = Double.parseDouble(regionYField.getText().trim());
			double z = Double.parseDouble(regionZField.getText().trim());
			DungeonClientNetworking.sendAction(action, "", "", "", x, y, z, 0, 0);
		} catch (NumberFormatException exception) {
			setLocalStatus(Text.translatable(KEY + "error.coords"), StatusKind.ERROR);
		}
	}

	private void fillWithPlayerPosition(TextFieldWidget xField, TextFieldWidget yField, TextFieldWidget zField, boolean blockCenter) {
		if (client == null || client.player == null) {
			return;
		}
		BlockPos position = client.player.getBlockPos();
		double offset = blockCenter ? 0.5D : 0.0D;
		xField.setText(format(position.getX() + offset));
		yField.setText(Integer.toString(position.getY()));
		zField.setText(format(position.getZ() + offset));
	}

	private void populateSpawnFields(SpawnDefinition spawn) {
		spawnIdField.setText(spawn.getId());
		entityIdField.setText(spawn.getEntityId());
		spawnXField.setText(format(spawn.getX()));
		spawnYField.setText(format(spawn.getY()));
		spawnZField.setText(format(spawn.getZ()));
		intervalField.setText(format(spawn.getIntervalTicks() / 20.0D));
		amountField.setText(Integer.toString(spawn.getBatchSize()));
		spawnCampField.setText(spawn.getCamp());
		spawnRouteField.setText(spawn.getRoute());
		SpawnStats stats = spawn.getStats();
		for (Map.Entry<SpawnStats.Stat, TextFieldWidget> entry : statFields.entrySet()) {
			Double value = stats.get(entry.getKey());
			entry.getValue().setText(value == null ? "" : format(value));
		}
		customNameField.setText(stats.getCustomName() == null ? "" : stats.getCustomName());
	}

	private void clearSpawnFields() {
		spawnIdField.setText("");
		if (entityIdField.getText().isBlank()) {
			entityIdField.setText("minecraft:zombie");
		}
		spawnXField.setText("");
		spawnYField.setText("");
		spawnZField.setText("");
		intervalField.setText("10");
		amountField.setText("1");
		spawnCampField.setText("");
		spawnRouteField.setText("");
		for (TextFieldWidget field : statFields.values()) {
			field.setText("");
		}
		customNameField.setText("");
	}

	private void resetConfirmations() {
		confirmDungeonDelete = false;
		confirmSpawnDelete = false;
		confirmMineDelete = false;
		confirmPortalDelete = false;
		confirmCampDelete = false;
		confirmRouteDelete = false;
	}

	private static void setLocalStatus(Text text, StatusKind kind) {
		statusText = text;
		statusKind = kind;
	}

	// ------------------------------------------------------------------ state helpers

	private static Optional<DungeonDefinition> findDungeon(String name) {
		if (name == null || name.isEmpty()) {
			return Optional.empty();
		}
		return serverDungeons.stream().filter(d -> d.getName().equalsIgnoreCase(name)).findFirst();
	}

	private static Optional<DungeonDefinition> findSelectedDungeon() {
		return findDungeon(selectedDungeonName);
	}

	private static Optional<SpawnDefinition> findSelectedSpawn() {
		if (selectedSpawnId.isEmpty()) {
			return Optional.empty();
		}
		return findSelectedDungeon().flatMap(dungeon -> dungeon.getSpawn(selectedSpawnId));
	}

	private static Optional<MineDefinition> findSelectedMine() {
		if (selectedMineId.isEmpty()) {
			return Optional.empty();
		}
		return findSelectedDungeon().flatMap(dungeon -> dungeon.getMine(selectedMineId));
	}

	private static Optional<PatrolRoute> findSelectedRoute() {
		if (selectedRouteId.isEmpty()) {
			return Optional.empty();
		}
		return findSelectedDungeon().flatMap(dungeon -> dungeon.getRoute(selectedRouteId));
	}

	private static Optional<CampDefinition> findSelectedCamp() {
		if (selectedCampId.isEmpty()) {
			return Optional.empty();
		}
		return findSelectedDungeon().flatMap(dungeon -> dungeon.getCamp(selectedCampId));
	}

	private Text highlightText() {
		return Text.translatable(KEY + (SpawnHighlightRenderer.isEnabled() ? "highlight.on" : "highlight.off"));
	}

	private boolean isEntityIdValid() {
		Identifier id = Identifier.tryParse(entityIdField.getText().trim());
		return id != null && Registries.ENTITY_TYPE.containsId(id);
	}

	/** True when the entity field names a registered entity of the dungeonmanager namespace. */
	private boolean isModEntitySelected() {
		Identifier id = Identifier.tryParse(entityIdField.getText().trim());
		return id != null && DungeonManager.MOD_ID.equals(id.getNamespace()) && Registries.ENTITY_TYPE.containsId(id);
	}

	// ------------------------------------------------------------------ entity autocomplete

	/**
	 * Mobs of the dungeonmanager namespace (summonable entities with attributes, so projectiles and the Goblin
	 * Devourer's crystal pillar are left out), sorted by id.
	 */
	private static List<Identifier> modMobIds() {
		List<Identifier> ids = new ArrayList<>();
		for (Identifier id : Registries.ENTITY_TYPE.getIds()) {
			if (DungeonManager.MOD_ID.equals(id.getNamespace())) {
				EntityType<?> type = Registries.ENTITY_TYPE.get(id);
				if (type.isSummonable() && DefaultAttributeRegistry.hasDefinitionFor(type)) {
					ids.add(id);
				}
			}
		}
		ids.sort(Identifier::compareTo);
		return ids;
	}

	/**
	 * Suggestions for the entity field. A complete registered id (the default one, or a mob already chosen) shows
	 * every mod mob so it can be switched; anything else filters by id or translated name.
	 */
	private List<Identifier> computeEntitySuggestions() {
		List<Identifier> all = modMobIds();
		String text = entityIdField.getText().trim().toLowerCase(java.util.Locale.ROOT);
		if (text.isEmpty() || isEntityIdValid()) {
			return all;
		}
		List<Identifier> matches = new ArrayList<>();
		for (Identifier id : all) {
			String name = Text.translatable(Registries.ENTITY_TYPE.get(id).getTranslationKey()).getString()
				.toLowerCase(java.util.Locale.ROOT);
			if (id.toString().contains(text) || name.contains(text)) {
				matches.add(id);
			}
		}
		return matches;
	}

	// ------------------------------------------------------------------ loot table autocomplete

	/** "No loot" first, then the mod's chest loot tables sent by the server. */
	private static List<LootOption> lootOptions() {
		List<LootOption> options = new ArrayList<>();
		options.add(NO_LOOT);
		for (Identifier id : serverLootTables) {
			options.add(new LootOption(id));
		}
		return options;
	}

	/**
	 * Readable name of a loot table: its translation ({@code loot_table.<namespace>.<path with dots>}) when there is
	 * one, otherwise a name made from its path ({@code chests/goblin_camp_floor2} -> "Goblin camp floor 2").
	 */
	private static Text lootName(Identifier id) {
		if (id == null) {
			return Text.translatable("loot_table.dungeonmanager.none");
		}
		String key = "loot_table." + id.getNamespace() + "." + id.getPath().replace('/', '.');
		if (Language.getInstance().hasTranslation(key)) {
			return Text.translatable(key);
		}
		String path = id.getPath().replaceFirst("^chests/", "").replace('/', ' ').replace('_', ' ')
			.replaceAll("([a-zA-Z])(\\d)", "$1 $2").trim();
		return Text.literal(path.isEmpty() ? id.toString() : Character.toUpperCase(path.charAt(0)) + path.substring(1));
	}

	/** The option whose name or id is exactly {@code text}, if any. */
	private static Optional<LootOption> findLootOption(String text) {
		String trimmed = text.trim();
		for (LootOption option : lootOptions()) {
			if (lootName(option.id()).getString().equalsIgnoreCase(trimmed)
					|| (option.id() != null && option.id().toString().equals(trimmed))) {
				return Optional.of(option);
			}
		}
		return Optional.empty();
	}

	/** Every option while the field is empty or holds a known table; otherwise those whose name or id contain it. */
	private List<LootOption> computeLootSuggestions(String text) {
		List<LootOption> all = lootOptions();
		String typed = text.trim().toLowerCase(java.util.Locale.ROOT);
		if (typed.isEmpty() || findLootOption(text).isPresent()) {
			return all;
		}
		List<LootOption> matches = new ArrayList<>();
		for (LootOption option : all) {
			if (lootName(option.id()).getString().toLowerCase(java.util.Locale.ROOT).contains(typed)
					|| (option.id() != null && option.id().toString().contains(typed))) {
				matches.add(option);
			}
		}
		return matches;
	}

	/**
	 * Loot table id to send for the Loot field: a known table's name gives its id, empty or "No loot" gives "" (the
	 * chests open empty) and anything else is sent as typed (an id written by hand; the server checks it exists).
	 */
	private String resolveLootTable() {
		String text = campLootField.getText().trim();
		if (text.isEmpty()) {
			return "";
		}
		return findLootOption(text).map(option -> option.id() == null ? "" : option.id().toString()).orElse(text);
	}

	/** Shows a loot table in the Loot field by its readable name when it is a known one (its id otherwise). */
	private void setLootField(String lootTable) {
		Identifier id = lootTable == null || lootTable.isBlank() ? null : Identifier.tryParse(lootTable.trim());
		if (lootTable == null || lootTable.isBlank()) {
			campLootField.setText(lootName(null).getString());
		} else if (id != null && serverLootTables.contains(id)) {
			campLootField.setText(lootName(id).getString());
		} else {
			campLootField.setText(lootTable.trim());
		}
		campLootField.setCursorToStart();
		if (lootDropdown != null) {
			lootDropdown.refresh();
		}
	}

	/** Base value of a stat for the entity in the form, or null when it cannot be read. */
	@SuppressWarnings("unchecked")
	private Double baseStatValue(SpawnStats.Stat stat) {
		if (stat == SpawnStats.Stat.REGENERATION) {
			return 0.0D;
		}
		Identifier id = Identifier.tryParse(entityIdField.getText().trim());
		if (id == null || !Registries.ENTITY_TYPE.containsId(id)) {
			return null;
		}
		EntityType<?> type = Registries.ENTITY_TYPE.get(id);
		if (stat == SpawnStats.Stat.MANA_DAMAGE) {
			return Math.round(ManaDamage.defaultShare(type) * 1000.0D) / 10.0D;
		}
		EntityAttribute attribute = DungeonMobEntity.attributeFor(stat);
		try {
			if (!DefaultAttributeRegistry.hasDefinitionFor(type)) {
				return null;
			}
			DefaultAttributeContainer container = DefaultAttributeRegistry.get((EntityType<? extends LivingEntity>) type);
			return container.has(attribute) ? container.getBaseValue(attribute) : null;
		} catch (RuntimeException exception) {
			return null;
		}
	}

	/** True when a stat field holds something that is not a number inside the allowed range. */
	private boolean isStatFieldInvalid(SpawnStats.Stat stat, TextFieldWidget field) {
		String text = field.getText().trim();
		if (text.isEmpty()) {
			return false;
		}
		try {
			return !stat.isValid(parseNumber(text));
		} catch (NumberFormatException exception) {
			return true;
		}
	}

	private int countStatOverrides() {
		int count = customNameField.getText().isBlank() ? 0 : 1;
		for (TextFieldWidget field : statFields.values()) {
			if (!field.getText().isBlank()) {
				count++;
			}
		}
		return count;
	}

	/** Accepts "30", "2.5" or "2,5". */
	private static double parseSeconds(String text) {
		return parseNumber(text);
	}

	private static double parseNumber(String text) {
		double value = Double.parseDouble(text.trim().replace(',', '.'));
		if (!Double.isFinite(value)) {
			throw new NumberFormatException("Not a finite number");
		}
		return value;
	}

	/** 90 -> "1 min 30 s", 5400 -> "1 h 30 min". */
	private static String humanDuration(long totalSeconds) {
		long hours = totalSeconds / 3600;
		long minutes = (totalSeconds % 3600) / 60;
		long seconds = totalSeconds % 60;
		StringBuilder builder = new StringBuilder();
		if (hours > 0) {
			builder.append(hours).append(" h");
		}
		if (minutes > 0) {
			builder.append(builder.isEmpty() ? "" : " ").append(minutes).append(" min");
		}
		if (seconds > 0 && hours == 0) {
			builder.append(builder.isEmpty() ? "" : " ").append(seconds).append(" s");
		}
		return builder.toString();
	}

	/** "Minas (2)" when it fits in the switch button, "Minas" otherwise. */
	private Text sectionLabel(String key, int count, FlatButton button) {
		Text withCount = Text.translatable(KEY + key + "_count", count);
		return textRenderer.getWidth(withCount) + 6 <= button.getWidth() ? withCount : Text.translatable(KEY + key);
	}

	@Override
	public void removed() {
		SpawnHighlightRenderer.setAreaPreview(null, null);
		SpawnHighlightRenderer.setRouteDraft(null, -1, false, "");
		super.removed();
	}

	private static String format(double value) {
		return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
	}

	private static String shortDimension(String dimension) {
		return dimension.startsWith("minecraft:") ? dimension.substring("minecraft:".length()) : dimension;
	}

	/** Shows/hides widgets for the current view and refreshes dynamic labels. */
	private void updateWidgetStates() {
		boolean spawnView = findSelectedDungeon().isPresent();
		for (FlatButton button : spawnViewButtons) {
			button.visible = spawnView;
		}
		boolean modEntity = isModEntitySelected();
		if (!modEntity) {
			formTab = FormTab.GENERAL;
		}
		boolean generalTab = formTab == FormTab.GENERAL;
		for (TextFieldWidget field : generalTabFields) {
			field.setVisible(spawnView && generalTab);
		}
		for (FlatButton button : generalTabButtons) {
			button.visible = spawnView && generalTab;
		}
		for (TextFieldWidget field : statsTabFields) {
			field.setVisible(spawnView && !generalTab);
		}
		generalTabButton.setHighlighted(generalTab);
		statsTabButton.setHighlighted(!generalTab);
		statsTabButton.active = modEntity;
		int overrides = countStatOverrides();
		statsTabButton.setMessage(overrides > 0 && modEntity
			? Text.translatable(KEY + "tab.stats_count", overrides)
			: Text.translatable(KEY + "tab.stats"));
		for (Map.Entry<SpawnStats.Stat, TextFieldWidget> entry : statFields.entrySet()) {
			TextFieldWidget field = entry.getValue();
			Double base = field.getText().isEmpty() ? baseStatValue(entry.getKey()) : null;
			field.setSuggestion(base == null ? null : format(base));
			field.setEditableColor(isStatFieldInvalid(entry.getKey(), field) ? UiTheme.ERROR : UiTheme.TEXT);
		}
		customNameField.setSuggestion(customNameField.getText().isEmpty()
			? Text.translatable(KEY + "stat.name_hint").getString() : null);
		// Spawns / Mines / Camps section: hide the widgets of the others.
		boolean minesSection = spawnView && section == Section.MINES;
		boolean campsSection = spawnView && section == Section.CAMPS;
		boolean routesSection = spawnView && section == Section.ROUTES;
		boolean portalsSection = spawnView && section == Section.PORTALS;
		if (minesSection || campsSection || routesSection || portalsSection) {
			for (FlatButton button : spawnSectionButtons) {
				button.visible = false;
			}
			for (TextFieldWidget field : spawnViewFields) {
				field.setVisible(false);
			}
		}
		for (FlatButton button : mineViewButtons) {
			button.visible = minesSection;
		}
		for (TextFieldWidget field : mineViewFields) {
			field.setVisible(minesSection);
			field.setEditableColor(isMineFieldInvalid(field) ? UiTheme.ERROR : UiTheme.TEXT);
		}
		findSelectedDungeon().ifPresent(dungeon -> {
			minesSectionButton.setMessage(sectionLabel("section.mines", dungeon.getMines().size(), minesSectionButton));
			campsSectionButton.setMessage(sectionLabel("section.camps", dungeon.getCamps().size(), campsSectionButton));
			routesSectionButton.setMessage(sectionLabel("section.routes", dungeon.getRoutes().size(), routesSectionButton));
			portalsSectionButton.setMessage(sectionLabel("section.portals", dungeon.getPortals().size(), portalsSectionButton));
		});
		portalsSectionButton.setHighlighted(section == Section.PORTALS);
		updatePortalWidgetStates(portalsSection);
		routesSectionButton.setHighlighted(section == Section.ROUTES);
		updateRouteWidgetStates(routesSection);
		minesSectionButton.setHighlighted(section == Section.MINES);
		campsSectionButton.setHighlighted(section == Section.CAMPS || section == Section.SPAWNS);
		for (FlatButton button : campViewButtons) {
			button.visible = campsSection;
		}
		for (TextFieldWidget field : campViewFields) {
			field.setVisible(campsSection);
			field.setEditableColor(isCampFieldInvalid(field) ? UiTheme.ERROR : UiTheme.TEXT);
		}
		Optional<CampDefinition> camp = findSelectedCamp();
		saveCampButton.setMessage(Text.translatable(KEY + (camp.isPresent() ? "camp.save" : "camp.add")));
		resetCampButton.active = camp.isPresent();
		toggleCampButton.active = camp.isPresent();
		toggleCampButton.setMessage(Text.translatable(KEY + (camp.map(CampDefinition::isEnabled).orElse(true)
			? "camp.pause" : "camp.resume")));
		removeCampButton.active = camp.isPresent();
		removeCampButton.setStyle(confirmCampDelete ? FlatButton.Style.DANGER : FlatButton.Style.NORMAL);
		removeCampButton.setMessage(Text.translatable(KEY + (confirmCampDelete ? "confirm" : "camp.remove")));
		spawnCampField.setEditableColor(isSpawnCampInvalid() ? UiTheme.ERROR : UiTheme.TEXT);
		spawnRouteField.setEditableColor(isSpawnRouteInvalid() ? UiTheme.ERROR : UiTheme.TEXT);
		spawnRouteField.setSuggestion(spawnRouteField.getText().isEmpty()
			? Text.translatable(KEY + "spawn.route_none").getString() : null);
		spawnCampField.setSuggestion(spawnCampField.getText().isEmpty()
			? Text.translatable(KEY + "spawn.camp_none").getString() : null);
		// In a camp the spawn's own interval does not count.
		intervalField.setEditableColor(spawnCampField.getText().isBlank() ? UiTheme.TEXT : UiTheme.TEXT_DISABLED);
		mineFillerField.setSuggestion(mineFillerField.getText().isEmpty()
			? Text.translatable(KEY + "mine.filler_auto").getString() : null);
		mineExtraField.setSuggestion(mineExtraField.getText().isEmpty()
			? Text.translatable(KEY + "mine.extra_hint").getString() : null);
		Optional<MineDefinition> mine = findSelectedMine();
		saveMineButton.setMessage(Text.translatable(KEY + (mine.isPresent() ? "mine.save" : "mine.add")));
		captureMineButton.active = mine.isPresent();
		restoreMineButton.active = mine.isPresent();
		toggleMineButton.active = mine.isPresent();
		toggleMineButton.setMessage(Text.translatable(KEY + (mine.map(MineDefinition::isEnabled).orElse(true)
			? "mine.pause" : "mine.resume")));
		removeMineButton.active = mine.isPresent();
		removeMineButton.setStyle(confirmMineDelete ? FlatButton.Style.DANGER : FlatButton.Style.NORMAL);
		removeMineButton.setMessage(Text.translatable(KEY + (confirmMineDelete ? "confirm" : "mine.remove")));
		BlockPos[] corners = minesSection ? mineFormCorners() : campsSection ? campFormCorners()
			: portalsSection ? portalFormCorners() : null;
		SpawnHighlightRenderer.setAreaPreview(corners == null ? null : corners[0], corners == null ? null : corners[1]);

		boolean scalingView = settingsView && !spawnView;
		for (FlatButton button : createViewButtons) {
			button.visible = !spawnView && !scalingView;
		}
		for (TextFieldWidget field : createViewFields) {
			field.setVisible(!spawnView && !scalingView);
		}
		saveScalingButton.visible = scalingView;
		for (TextFieldWidget field : scalingFields) {
			field.setVisible(scalingView);
			field.setEditableColor(parsePercent(field) == null ? UiTheme.ERROR : UiTheme.TEXT);
		}
		scalingViewButton.setHighlighted(scalingView);
		floorField.setVisible(spawnView);
		Optional<DungeonDefinition> floorDungeon = findSelectedDungeon();
		if (floorDungeon.isPresent() && !floorField.isFocused()
				&& (!floorDungeon.get().getName().equalsIgnoreCase(String.valueOf(floorFieldDungeon))
					|| floorDungeon.get().getFloor() != floorFieldValue)) {
			// Another dungeon selected, or the server changed the floor: show the saved value.
			floorFieldDungeon = floorDungeon.get().getName();
			floorFieldValue = floorDungeon.get().getFloor();
			floorField.setText(floorFieldValue > 0 ? Integer.toString(floorFieldValue) : "");
		}
		floorField.setEditableColor(isFloorFieldInvalid() ? UiTheme.ERROR : UiTheme.TEXT);
		floorField.setSuggestion(floorField.getText().isEmpty() ? "-" : null);
		if (getFocused() instanceof TextFieldWidget focused && !focused.isVisible()) {
			setFocused(null);
		}

		Optional<SpawnDefinition> spawn = findSelectedSpawn();
		saveSpawnButton.setMessage(Text.translatable(KEY + (spawn.isPresent() ? "spawn.save" : "spawn.add")));
		toggleSpawnButton.active = spawn.isPresent();
		toggleSpawnButton.setMessage(Text.translatable(KEY + (spawn.map(SpawnDefinition::isEnabled).orElse(true)
			? "spawn.pause" : "spawn.resume")));
		removeSpawnButton.active = spawn.isPresent();
		removeSpawnButton.setStyle(confirmSpawnDelete ? FlatButton.Style.DANGER : FlatButton.Style.NORMAL);
		removeSpawnButton.setMessage(Text.translatable(KEY + (confirmSpawnDelete ? "confirm" : "spawn.remove")));
		deleteDungeonButton.setStyle(confirmDungeonDelete ? FlatButton.Style.DANGER : FlatButton.Style.NORMAL);
		deleteDungeonButton.setMessage(Text.translatable(KEY + (confirmDungeonDelete ? "confirm" : "delete")));
		highlightButton.setHighlighted(SpawnHighlightRenderer.isEnabled());
		highlightButton.setMessage(highlightText());
		entityIdField.setEditableColor(isEntityIdValid() ? UiTheme.TEXT : UiTheme.ERROR);
		entityDropdown.update();
		lootDropdown.update();
		routeDropdown.update();
	}

	// ------------------------------------------------------------------ rendering

	@Override
	public void render(DrawContext context, int mouseX, int mouseY, float delta) {
		updateWidgetStates();
		context.fill(0, 0, this.width, this.height, UiTheme.BACKDROP);

		// Panel, title bar, sidebar, status bar
		UiTheme.panel(context, panelX, panelY, panelWidth, panelHeight, UiTheme.PANEL, UiTheme.BORDER);
		context.fill(panelX + 1, panelY + 1, panelX + panelWidth - 1, bodyY, UiTheme.PANEL_DARK);
		context.fill(panelX, bodyY, panelX + panelWidth, bodyY + 1, UiTheme.BORDER);
		context.fill(panelX + 1, bodyY + 1, panelX + sidebarWidth, bodyBottom, UiTheme.PANEL_DARK);
		context.fill(panelX + sidebarWidth, bodyY + 1, panelX + sidebarWidth + 1, bodyBottom, UiTheme.BORDER);
		context.fill(panelX, bodyBottom, panelX + panelWidth, bodyBottom + 1, UiTheme.BORDER);
		context.fill(panelX + 1, bodyBottom + 1, panelX + panelWidth - 1, panelY + panelHeight - 1, UiTheme.PANEL_DARK);

		context.fill(panelX + 6, panelY + 6, panelX + 9, panelY + 12, UiTheme.ACCENT);
		context.drawText(textRenderer, getTitle(), panelX + 13, panelY + 5, UiTheme.TEXT, false);

		// Sidebar
		Text dungeonsCaption = Text.translatable(KEY + "dungeons", serverDungeons.size());
		UiTheme.caption(context, textRenderer, dungeonsCaption, panelX + 8, bodyY + 6);
		dungeonList.setItems(serverDungeons);
		dungeonList.render(context, textRenderer, mouseX, mouseY);

		Optional<DungeonDefinition> selected = findSelectedDungeon();
		if (selected.isPresent()) {
			renderSpawnView(context, selected.get(), mouseX, mouseY);
		} else if (settingsView) {
			renderScalingView(context);
		} else {
			renderCreateView(context);
		}

		drawFieldFrames(context);
		super.render(context, mouseX, mouseY, delta);

		// Status bar
		int statusColor = switch (statusKind) {
			case SUCCESS -> UiTheme.SUCCESS;
			case ERROR -> UiTheme.ERROR;
			default -> UiTheme.TEXT_DIM;
		};
		String icon = switch (statusKind) {
			case SUCCESS -> "✔ ";
			case ERROR -> "✖ ";
			default -> "• ";
		};
		UiTheme.drawTrimmed(context, textRenderer, Text.literal(icon).append(statusText),
			panelX + 8, bodyBottom + 5, panelWidth - 16, statusColor);
		entityDropdown.render(context, textRenderer, mouseX, mouseY);
		lootDropdown.render(context, textRenderer, mouseX, mouseY);
		routeDropdown.render(context, textRenderer, mouseX, mouseY);
		renderStatTooltip(context, mouseX, mouseY);
	}

	private void renderSpawnView(DrawContext context, DungeonDefinition dungeon, int mouseX, int mouseY) {
		int x = detailX + PAD;
		Text floorLabel = Text.translatable(KEY + "floor");
		int floorLabelX = floorField.getX() - 4 - 4 - textRenderer.getWidth(floorLabel);
		context.drawText(textRenderer, floorLabel, floorLabelX, bodyY + 11, UiTheme.TEXT_DIM, false);
		int headerRight = floorLabelX - 6;
		UiTheme.drawTrimmed(context, textRenderer, Text.literal(dungeon.getName()), x, bodyY + 6, headerRight - x, UiTheme.TEXT);
		int sizeX = dungeon.getMaxX() - dungeon.getMinX() + 1;
		int sizeY = dungeon.getMaxY() - dungeon.getMinY() + 1;
		int sizeZ = dungeon.getMaxZ() - dungeon.getMinZ() + 1;
		Text info = Text.literal(shortDimension(dungeon.getDimension()) + " · " + sizeX + "×" + sizeY + "×" + sizeZ
			+ " · (" + dungeon.getMinX() + ", " + dungeon.getMinY() + ", " + dungeon.getMinZ() + ") → ("
			+ dungeon.getMaxX() + ", " + dungeon.getMaxY() + ", " + dungeon.getMaxZ() + ")");
		UiTheme.drawTrimmed(context, textRenderer, info, x, bodyY + 18, headerRight - x, UiTheme.TEXT_DIM);
		context.fill(detailX, bodyY + HEADER_HEIGHT, detailX + detailWidth, bodyY + HEADER_HEIGHT + 1, UiTheme.BORDER);

		// Spawn or mine list (the Spawns / Mines switch sits above it)
		UiTheme.panel(context, spawnListX - 1, listTop() - 1, spawnListWidth + 2, bodyBottom - PAD - listTop() + 2,
			UiTheme.PANEL_DARK, UiTheme.BORDER);
		context.fill(formX - 5, contentY, formX - 4, bodyBottom - PAD, UiTheme.BORDER);
		if (section == Section.MINES) {
			mineList.setItems(dungeon.getMines());
			mineList.render(context, textRenderer, mouseX, mouseY);
			renderMineForm(context);
			return;
		}
		if (section == Section.PORTALS) {
			portalList.setItems(dungeon.getPortals());
			portalList.render(context, textRenderer, mouseX, mouseY);
			renderPortalForm(context);
			return;
		}
		if (section == Section.ROUTES) {
			routeList.setItems(dungeon.getRoutes());
			routeList.render(context, textRenderer, mouseX, mouseY);
			pointList.setItems(pointIndices());
			pointList.render(context, textRenderer, mouseX, mouseY);
			renderRouteForm(context);
			return;
		}
		// Camps section: the camp tree, with the form of the selected camp or spawn.
		campTree.setItems(campTreeRows(dungeon));
		campTree.render(context, textRenderer, mouseX, mouseY);
		if (section == Section.CAMPS) {
			renderCampForm(context);
			return;
		}

		int row = formTop + 4;
		if (formTab == FormTab.STATS) {
			renderStatsLabels(context, row);
			return;
		}

		// Form labels
		label(context, "spawn.id", formX, row);
		label(context, "spawn.entity", formX, row + ROW_STEP);
		label(context, "spawn.position", formX, row + 2 * ROW_STEP);
		label(context, "spawn.interval", formX, row + 3 * ROW_STEP);
		label(context, "spawn.amount", formX, row + 4 * ROW_STEP);
		Text intervalHint = Text.translatable(KEY + "seconds");
		if (!spawnCampField.getText().isBlank()) {
			intervalHint = Text.translatable(KEY + "spawn.interval_camp");
		} else try {
			long seconds = Math.round(parseSeconds(intervalField.getText()));
			if (seconds >= 60) {
				intervalHint = Text.translatable(KEY + "seconds_equals", humanDuration(seconds));
			}
		} catch (NumberFormatException ignored) {
			// Invalid input is reported on save.
		}
		Text routeLabel = Text.translatable(KEY + "spawn.route");
		int routeLabelX = spawnRouteField.getX() - 4 - textRenderer.getWidth(routeLabel) - 2;
		UiTheme.drawTrimmed(context, textRenderer, intervalHint, formX + labelWidth + 54, row + 3 * ROW_STEP,
			routeLabelX - 6 - (formX + labelWidth + 54), UiTheme.TEXT_DIM);
		context.drawText(textRenderer, routeLabel, routeLabelX, row + 3 * ROW_STEP, UiTheme.TEXT_DIM, false);
		Text campLabel = Text.translatable(KEY + "spawn.camp");
		context.drawText(textRenderer, campLabel, spawnCampField.getX() - 4 - textRenderer.getWidth(campLabel) - 2,
			row + 4 * ROW_STEP, UiTheme.TEXT_DIM, false);
		int messageY = row + 5 * ROW_STEP + 22;
		// Only when it fits above the status bar (small screens rely on the red field frame).
		if (!entityIdField.getText().isBlank() && !isEntityIdValid() && messageY + 9 <= bodyBottom - 2) {
			UiTheme.drawTrimmed(context, textRenderer, Text.translatable(KEY + "error.entity"),
				formX, messageY, formWidth, UiTheme.ERROR);
		}
	}

	private void renderMineForm(DrawContext context) {
		int row = contentY + 2;
		label(context, "mine.id", formX, row);
		label(context, "mine.corner1", formX, row + ROW_STEP);
		label(context, "mine.corner2", formX, row + 2 * ROW_STEP);
		label(context, "mine.interval", formX, row + 3 * ROW_STEP);
		context.drawText(textRenderer, Text.literal("s"), mineIntervalField.getX() + mineIntervalField.getWidth() + 6,
			row + 3 * ROW_STEP, UiTheme.TEXT_DIM, false);
		context.drawText(textRenderer, Text.translatable(KEY + "mine.filler"), mineFillerField.getX() - 4
			- textRenderer.getWidth(Text.translatable(KEY + "mine.filler")) - 2, row + 3 * ROW_STEP, UiTheme.TEXT_DIM, false);
		label(context, "mine.extra", formX, row + 4 * ROW_STEP);

		int infoY = mineButtonsBottom + 6;
		if (infoY + 9 > bodyBottom - 2) {
			return;
		}
		Text info = findSelectedMine()
			.<Text>map(mine -> Text.translatable(KEY + "mine.info", mine.getOreCount(), mine.getDepletedCount(),
				mine.getMaxX() - mine.getMinX() + 1, mine.getMaxY() - mine.getMinY() + 1, mine.getMaxZ() - mine.getMinZ() + 1))
			.orElse(Text.translatable(KEY + "mine.hint"));
		UiTheme.drawTrimmed(context, textRenderer, info, formX, infoY, formWidth, UiTheme.TEXT_DIM);
	}

	private void renderCampForm(DrawContext context) {
		int row = contentY + 2;
		label(context, "camp.id", formX, row);
		label(context, "camp.corner1", formX, row + ROW_STEP);
		label(context, "camp.corner2", formX, row + 2 * ROW_STEP);
		label(context, "camp.cooldown", formX, row + 3 * ROW_STEP);
		label(context, "camp.loot", formX, row + 4 * ROW_STEP);
		Text cooldownHint = Text.literal("s");
		try {
			long seconds = Math.round(parseSeconds(campCooldownField.getText()));
			if (seconds >= 60) {
				cooldownHint = Text.translatable(KEY + "seconds_equals", humanDuration(seconds));
			}
		} catch (NumberFormatException ignored) {
			// Invalid input is reported on save.
		}
		int hintX = campCooldownField.getX() + campCooldownField.getWidth() + 8;
		UiTheme.drawTrimmed(context, textRenderer, cooldownHint, hintX, row + 3 * ROW_STEP,
			campTypeButton.getX() - 4 - hintX, UiTheme.TEXT_DIM);

		int infoY = campButtonsBottom + 6;
		if (infoY + 9 > bodyBottom - 2) {
			return;
		}
		Optional<CampDefinition> camp = findSelectedCamp();
		if (camp.isEmpty()) {
			UiTheme.drawTrimmed(context, textRenderer, Text.translatable(KEY + "camp.hint"), formX, infoY, formWidth,
				UiTheme.TEXT_DIM);
			return;
		}
		int members = findSelectedDungeon().map(d -> d.getCampSpawns(camp.get().getId()).size()).orElse(0);
		Text info = Text.translatable(KEY + (camp.get().isBossZone() ? "camp.info_boss" : "camp.info"), members,
			campStatusText(camp.get()));
		UiTheme.drawTrimmed(context, textRenderer, info, formX, infoY, formWidth,
			campStatusColor(camp.get().getSummaryStatus()));
		if (members == 0 && infoY + 21 <= bodyBottom - 2) {
			UiTheme.drawTrimmed(context, textRenderer, Text.translatable(KEY + "camp.no_spawns"), formX, infoY + 12,
				formWidth, UiTheme.TEXT_DISABLED);
		}
	}

	private void renderStatsLabels(DrawContext context, int row) {
		SpawnStats.Stat[] stats = SpawnStats.Stat.values();
		for (int i = 0; i < stats.length; i++) {
			int columnX = formX + (i % 2) * (statColumnWidth + 6);
			UiTheme.drawTrimmed(context, textRenderer, Text.translatable(KEY + "stat." + stats[i].key()),
				columnX, row + (i / 2) * ROW_STEP, STAT_LABEL_WIDTH - 3, UiTheme.TEXT_DIM);
		}
		UiTheme.drawTrimmed(context, textRenderer, Text.translatable(KEY + "stat.name"),
			formX + statColumnWidth + 6, row + 4 * ROW_STEP, STAT_LABEL_WIDTH - 3, UiTheme.TEXT_DIM);
		int messageY = row + 5 * ROW_STEP + 22;
		if (messageY + 9 <= bodyBottom - 2) {
			UiTheme.drawTrimmed(context, textRenderer, Text.translatable(KEY + "stats.hint"),
				formX, messageY, formWidth, UiTheme.TEXT_DISABLED);
		}
	}

	/** Full name, base value and allowed range of the stat under the mouse (Stats tab only). */
	private void renderStatTooltip(DrawContext context, int mouseX, int mouseY) {
		if (formTab != FormTab.STATS || section != Section.SPAWNS || findSelectedDungeon().isEmpty()) {
			return;
		}
		SpawnStats.Stat[] stats = SpawnStats.Stat.values();
		for (int i = 0; i < stats.length; i++) {
			int columnX = formX + (i % 2) * (statColumnWidth + 6);
			int rowY = formTop + (i / 2) * ROW_STEP;
			if (mouseX >= columnX && mouseX < columnX + STAT_LABEL_WIDTH && mouseY >= rowY && mouseY < rowY + FIELD_HEIGHT) {
				SpawnStats.Stat stat = stats[i];
				Double base = baseStatValue(stat);
				List<Text> lines = new ArrayList<>();
				lines.add(Text.translatable(KEY + "stat." + stat.key() + ".full"));
				lines.add(Text.translatable(KEY + "stat.base", base == null ? "?" : format(base)));
				lines.add(Text.translatable(KEY + "stat.range", SpawnStats.formatNumber(stat.min()),
					SpawnStats.formatNumber(stat.max())));
				context.drawTooltip(textRenderer, lines, mouseX, mouseY);
				return;
			}
		}
	}

	private void renderScalingView(DrawContext context) {
		int x = detailX + PAD;
		int width = detailWidth - 2 * PAD;
		context.drawText(textRenderer, Text.translatable(KEY + "scaling.title"), x, bodyY + 6, UiTheme.TEXT, false);
		UiTheme.drawTrimmed(context, textRenderer, Text.translatable(KEY + "scaling.hint"), x, bodyY + 18, width,
			UiTheme.TEXT_DIM);
		context.fill(detailX, bodyY + HEADER_HEIGHT, detailX + detailWidth, bodyY + HEADER_HEIGHT + 1, UiTheme.BORDER);

		int row = contentY + 4;
		label(context, "scaling.health", x, row);
		label(context, "scaling.damage", x, row + ROW_STEP);
		label(context, "scaling.regen", x, row + 2 * ROW_STEP);
		int rangeX = scalingHealthField.getX() + scalingHealthField.getWidth() + 10;
		UiTheme.drawTrimmed(context, textRenderer, Text.translatable(KEY + "scaling.range",
			SpawnStats.formatNumber(FloorScaling.MIN_PERCENT), SpawnStats.formatNumber(FloorScaling.MAX_PERCENT)),
			rangeX, row, x + width - rangeX, UiTheme.TEXT_DISABLED);

		// Preview with the typed values (the saved ones where a field is invalid)
		Double health = parsePercent(scalingHealthField);
		Double damage = parsePercent(scalingDamageField);
		Double regen = parsePercent(scalingRegenField);
		double healthPercent = health == null ? serverScaling.getHealthPercent() : health;
		double damagePercent = damage == null ? serverScaling.getDamagePercent() : damage;
		double regenPercent = regen == null ? serverScaling.getRegenPercent() : regen;
		int previewY = row + 4 * ROW_STEP + 2;
		if (previewY + 9 > bodyBottom - 2) {
			return;
		}
		UiTheme.caption(context, textRenderer, Text.translatable(KEY + "scaling.preview_title"), x, previewY);
		for (int i = 0; i < PREVIEW_FLOORS.length; i++) {
			int lineY = previewY + 14 + i * 11;
			if (lineY + 9 > bodyBottom - 2) {
				return;
			}
			int floor = PREVIEW_FLOORS[i];
			UiTheme.drawTrimmed(context, textRenderer, Text.translatable(KEY + "scaling.preview", floor,
				formatMultiplier(FloorScaling.multiplier(healthPercent, floor)),
				formatMultiplier(FloorScaling.multiplier(damagePercent, floor)),
				formatMultiplier(FloorScaling.multiplier(regenPercent, floor))), x, lineY, width, UiTheme.TEXT_DIM);
		}
	}

	private void renderCreateView(DrawContext context) {
		int x = detailX + PAD;
		int width = detailWidth - 2 * PAD;
		context.drawText(textRenderer, Text.translatable(KEY + "new.title"), x, bodyY + 6, UiTheme.TEXT, false);
		UiTheme.drawTrimmed(context, textRenderer, Text.translatable(KEY + "new.hint"), x, bodyY + 18, width, UiTheme.TEXT_DIM);
		context.fill(detailX, bodyY + HEADER_HEIGHT, detailX + detailWidth, bodyY + HEADER_HEIGHT + 1, UiTheme.BORDER);

		int valueX = x + 56;
		int valueWidth = width - 56 - 80;
		int row = contentY + 4;
		label(context, "corner1", x, row);
		cornerValue(context, serverPos1, valueX, row, valueWidth);
		label(context, "corner2", x, row + ROW_STEP);
		cornerValue(context, serverPos2, valueX, row + ROW_STEP, valueWidth);
		label(context, "coords", x, row + 2 * ROW_STEP);

		int infoY = row + 3 * ROW_STEP;
		label(context, "size", x, infoY);
		Text sizeText;
		if (serverPos1 != null && serverPos2 != null) {
			int sx = Math.abs(serverPos1.getX() - serverPos2.getX()) + 1;
			int sy = Math.abs(serverPos1.getY() - serverPos2.getY()) + 1;
			int sz = Math.abs(serverPos1.getZ() - serverPos2.getZ()) + 1;
			sizeText = Text.translatable(KEY + "size_value", sx, sy, sz, shortDimension(selectionDimension));
		} else {
			sizeText = Text.translatable(KEY + "size_missing");
		}
		UiTheme.drawTrimmed(context, textRenderer, sizeText, valueX, infoY, width - 56, UiTheme.TEXT_DIM);

		label(context, "name", x, row + 4 * ROW_STEP + 6);
		UiTheme.drawTrimmed(context, textRenderer, Text.translatable(KEY + "name_hint"), valueX,
			row + 5 * ROW_STEP + 6, width - 56, UiTheme.TEXT_DISABLED);
	}

	private void cornerValue(DrawContext context, BlockPos pos, int x, int y, int width) {
		if (pos == null) {
			context.drawText(textRenderer, Text.translatable(KEY + "unset"), x, y, UiTheme.TEXT_DISABLED, false);
		} else {
			UiTheme.drawTrimmed(context, textRenderer, Text.literal(pos.getX() + ", " + pos.getY() + ", " + pos.getZ()),
				x, y, width, UiTheme.ACCENT);
		}
	}

	private void label(DrawContext context, String key, int x, int y) {
		context.drawText(textRenderer, Text.translatable(KEY + key), x, y, UiTheme.TEXT_DIM, false);
	}

	private void drawFieldFrames(DrawContext context) {
		for (TextFieldWidget field : framedFields) {
			if (!field.isVisible()) {
				continue;
			}
			int x = field.getX() - 4;
			int y = field.getY() - 4;
			int width = field.getWidth() + 8;
			int border = field.isFocused() ? UiTheme.ACCENT : UiTheme.BORDER_LIGHT;
			if (field == entityIdField && !field.getText().isBlank() && !isEntityIdValid()) {
				border = UiTheme.ERROR;
			}
			for (Map.Entry<SpawnStats.Stat, TextFieldWidget> entry : statFields.entrySet()) {
				if (entry.getValue() == field && isStatFieldInvalid(entry.getKey(), field)) {
					border = UiTheme.ERROR;
				}
			}
			if (mineViewFields.contains(field) && isMineFieldInvalid(field)) {
				border = UiTheme.ERROR;
			}
			if ((field == floorField && isFloorFieldInvalid())
					|| (scalingFields.contains(field) && parsePercent(field) == null)) {
				border = UiTheme.ERROR;
			}
			if ((campViewFields.contains(field) && isCampFieldInvalid(field))
					|| (field == spawnCampField && isSpawnCampInvalid())
				|| (field == spawnRouteField && isSpawnRouteInvalid())
				|| (routeViewFields.contains(field) && isRouteFieldInvalid(field))) {
				border = UiTheme.ERROR;
			}
			UiTheme.panel(context, x, y, width, FIELD_HEIGHT, 0xFF121317, border);
		}
	}

	// ------------------------------------------------------------------ input

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		// The suggestion lists are drawn over other widgets, so they get the click first.
		if (entityDropdown.mouseClicked(mouseX, mouseY, button) || lootDropdown.mouseClicked(mouseX, mouseY, button)
				|| routeDropdown.mouseClicked(mouseX, mouseY, button)) {
			return true;
		}
		if (super.mouseClicked(mouseX, mouseY, button)) {
			return true;
		}
		// Clicking anywhere inside a field frame focuses that field.
		for (TextFieldWidget field : framedFields) {
			if (field.isVisible() && mouseX >= field.getX() - 4 && mouseX < field.getX() + field.getWidth() + 4
					&& mouseY >= field.getY() - 4 && mouseY < field.getY() - 4 + FIELD_HEIGHT) {
				setFocused(field);
				return true;
			}
		}
		if (button != 0) {
			return false;
		}
		if (dungeonList.mouseClicked(mouseX, mouseY)) {
			return true;
		}
		if (findSelectedDungeon().isPresent() && section == Section.ROUTES && pointList.mouseClicked(mouseX, mouseY)) {
			return true;
		}
		return findSelectedDungeon().isPresent() && currentList().mouseClicked(mouseX, mouseY);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
		if (entityDropdown.mouseScrolled(mouseX, mouseY, amount) || lootDropdown.mouseScrolled(mouseX, mouseY, amount)
				|| routeDropdown.mouseScrolled(mouseX, mouseY, amount)) {
			return true;
		}
		if (dungeonList.mouseScrolled(mouseX, mouseY, amount)) {
			return true;
		}
		if (findSelectedDungeon().isPresent() && section == Section.ROUTES
				&& pointList.mouseScrolled(mouseX, mouseY, amount)) {
			return true;
		}
		if (findSelectedDungeon().isPresent() && currentList().mouseScrolled(mouseX, mouseY, amount)) {
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, amount);
	}

	private ScrollList<?> currentList() {
		return switch (section) {
			case MINES -> mineList;
			case PORTALS -> portalList;
			case ROUTES -> routeList;
			default -> campTree;
		};
	}

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		if (entityDropdown.keyPressed(keyCode) || lootDropdown.keyPressed(keyCode) || routeDropdown.keyPressed(keyCode)) {
			return true;
		}
		if ((keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) && getFocused() == floorField
				&& floorField.isVisible()) {
			sendFloor();
			return true;
		}
		return super.keyPressed(keyCode, scanCode, modifiers);
	}

	@Override
	public boolean shouldPause() {
		return false;
	}
}
