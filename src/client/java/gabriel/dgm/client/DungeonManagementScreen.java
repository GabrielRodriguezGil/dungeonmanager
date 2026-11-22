package gabriel.dgm.client;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import gabriel.dgm.client.ui.FlatButton;
import gabriel.dgm.client.ui.ScrollList;
import gabriel.dgm.client.ui.UiTheme;
import gabriel.dgm.DungeonManager;
import gabriel.dgm.mobs.DungeonMobEntity;
import gabriel.dgm.model.CampDefinition;
import gabriel.dgm.model.DungeonDefinition;
import gabriel.dgm.model.FloorScaling;
import gabriel.dgm.model.MineDefinition;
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

	/** What the dungeon view lists: its spawns, its mines or its camps. */
	private enum Section { SPAWNS, MINES, CAMPS }

	private static Section section = Section.SPAWNS;
	private static String selectedMineId = "";
	private static String pendingMineSelection = "";
	private static String selectedCampId = "";
	/** Purple of the boss zones (list tag; the highlight uses the same hue). */
	private static final int BOSS_TAG_COLOR = 0xFFC77DFF;
	private static String pendingCampSelection = "";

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
	private ScrollList<SpawnDefinition> spawnList;
	private ScrollList<MineDefinition> mineList;
	private ScrollList<CampDefinition> campList;

	// Spawns / Mines switch and the widgets of each section
	private FlatButton spawnsSectionButton;
	private FlatButton minesSectionButton;
	private FlatButton campsSectionButton;
	private final List<FlatButton> spawnSectionButtons = new ArrayList<>();
	private final List<FlatButton> mineViewButtons = new ArrayList<>();
	private final List<TextFieldWidget> mineViewFields = new ArrayList<>();
	private final List<FlatButton> campViewButtons = new ArrayList<>();
	private final List<TextFieldWidget> campViewFields = new ArrayList<>();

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

	// Entity autocomplete (only the mod's own mobs are suggested)
	private static final int SUGGESTION_ROW_HEIGHT = 12;
	private static final int MAX_SUGGESTION_ROWS = 6;
	private List<Identifier> entitySuggestions = List.of();
	private int suggestionIndex;
	private int suggestionScroll;
	private boolean suggestionsDismissed;
	private String lastEntityText = "";

	public DungeonManagementScreen() {
		super(Text.translatable(KEY + "title"));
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
		if (!pendingSpawnSelection.isEmpty()
				&& findDungeon(selectedDungeonName).flatMap(d -> d.getSpawn(pendingSpawnSelection)).isPresent()) {
			selectedSpawnId = pendingSpawnSelection;
		}
		pendingSpawnSelection = "";
		if (!pendingMineSelection.isEmpty()
				&& findDungeon(selectedDungeonName).flatMap(d -> d.getMine(pendingMineSelection)).isPresent()) {
			selectedMineId = pendingMineSelection;
		}
		pendingMineSelection = "";
		if (!pendingCampSelection.isEmpty()
				&& findDungeon(selectedDungeonName).flatMap(d -> d.getCamp(pendingCampSelection)).isPresent()) {
			selectedCampId = pendingCampSelection;
		}
		pendingCampSelection = "";
		if (findDungeon(selectedDungeonName).isEmpty()) {
			selectDungeonStatic("");
		} else {
			if (findSelectedSpawn().isEmpty()) {
				selectedSpawnId = "";
			}
			if (findSelectedMine().isEmpty()) {
				selectedMineId = "";
			}
			if (findSelectedCamp().isEmpty()) {
				selectedCampId = "";
			}
		}
	}

	private static void selectDungeonStatic(String name) {
		if (!name.isEmpty()) {
			settingsView = false;
		}
		selectedDungeonName = name;
		selectedSpawnId = "";
		selectedMineId = "";
		selectedCampId = "";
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
		initCreateView();
		initScalingView();

		SpawnHighlightRenderer.selectDungeon(selectedDungeonName);
		findSelectedSpawn().ifPresentOrElse(this::populateSpawnFields, this::clearSpawnFields);
		findSelectedMine().ifPresentOrElse(this::populateMineFields, this::clearMineFields);
		findSelectedCamp().ifPresentOrElse(this::populateCampFields, this::clearCampFields);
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
				spawnList.resetScroll();
				mineList.resetScroll();
				campList.resetScroll();
				resetConfirmations();
				clearSpawnFields();
				clearMineFields();
				clearCampFields();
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
					"", 0, 0, 0, 0, 0, null);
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
				} else if (section == Section.CAMPS) {
					selectedCampId = "";
					clearCampFields();
					setFocused(campIdField);
				} else {
					selectedSpawnId = "";
					clearSpawnFields();
					setFocused(spawnIdField);
				}
			}, FlatButton.Style.NORMAL));
		spawnViewButtons.add(newSpawn);

		// Spawns / Mines / Camps switch, where the list caption used to be
		int switchWidth = (spawnListWidth - 20) / 3;
		spawnsSectionButton = addDrawableChild(new FlatButton(spawnListX, contentY - 2, switchWidth, TAB_HEIGHT,
			Text.translatable(KEY + "section.spawns"), button -> {
				section = Section.SPAWNS;
				resetConfirmations();
			}, FlatButton.Style.NORMAL));
		minesSectionButton = addDrawableChild(new FlatButton(spawnListX + switchWidth + 2, contentY - 2, switchWidth, TAB_HEIGHT,
			Text.translatable(KEY + "section.mines"), button -> {
				section = Section.MINES;
				resetConfirmations();
			}, FlatButton.Style.NORMAL));
		campsSectionButton = addDrawableChild(new FlatButton(spawnListX + 2 * (switchWidth + 2), contentY - 2, switchWidth,
			TAB_HEIGHT, Text.translatable(KEY + "section.camps"), button -> {
				section = Section.CAMPS;
				resetConfirmations();
			}, FlatButton.Style.NORMAL));
		spawnViewButtons.add(spawnsSectionButton);
		spawnViewButtons.add(minesSectionButton);
		spawnViewButtons.add(campsSectionButton);

		spawnList = new ScrollList<>(
			(context, spawn, rowX, rowY, rowWidth, selected, hovered) -> {
				boolean enabled = spawn.isEnabled();
				context.drawText(textRenderer, enabled ? "●" : "○", rowX + 6, rowY + 3,
					enabled ? UiTheme.SUCCESS : UiTheme.TEXT_DISABLED, false);
				int statsMarker = spawn.hasCustomStats() ? 10 : 0;
				int campMarker = spawn.hasCamp() ? 10 : 0;
				UiTheme.drawTrimmed(context, textRenderer, Text.literal(spawn.getId()), rowX + 16, rowY + 3,
					rowWidth - 20 - statsMarker - campMarker,
					enabled ? (selected ? UiTheme.TEXT : 0xFFC8CBD2) : UiTheme.TEXT_DISABLED);
				if (statsMarker > 0) {
					// Spawn with custom stats
					context.drawText(textRenderer, "✦", rowX + rowWidth - 10, rowY + 3,
						enabled ? UiTheme.ACCENT : UiTheme.TEXT_DISABLED, false);
				}
				if (campMarker > 0) {
					// Spawn that belongs to a camp
					context.drawText(textRenderer, "⌂", rowX + rowWidth - 10 - statsMarker, rowY + 3,
						enabled ? UiTheme.TEXT_DIM : UiTheme.TEXT_DISABLED, false);
				}
			},
			spawn -> spawn.getId().equalsIgnoreCase(selectedSpawnId),
			spawn -> {
				selectedSpawnId = spawn.getId();
				resetConfirmations();
				populateSpawnFields(spawn);
				setFocused(null);
			},
			Text.translatable(KEY + "no_spawns"));
		spawnList.setBounds(spawnListX, contentY + 14, spawnListWidth, bodyBottom - PAD - (contentY + 14));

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
		row += ROW_STEP;
		amountField = generalField(fieldX, row, 48, 2);
		int campLabelWidth = textRenderer.getWidth(Text.translatable(KEY + "spawn.camp")) + 6;
		int campX = fieldX + 48 + 12 + campLabelWidth;
		spawnCampField = generalField(campX, row, Math.max(30, fieldX + fieldWidth - campX), 32);

		// Stats tab: two columns of four numeric stats, then the custom name on its own row.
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
		customNameField = spawnField(formX + STAT_LABEL_WIDTH, formTop + 4 * ROW_STEP, formWidth - STAT_LABEL_WIDTH,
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
		mineList.setBounds(spawnListX, contentY + 14, spawnListWidth, bodyBottom - PAD - (contentY + 14));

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

	/** Camp form: same layout as the mine form. */
	private void initCampView() {
		campList = new ScrollList<>(
			(context, camp, rowX, rowY, rowWidth, selected, hovered) -> {
				CampDefinition.Status status = camp.getSummaryStatus();
				context.drawText(textRenderer, status == CampDefinition.Status.PAUSED ? "○" : "●", rowX + 6, rowY + 3,
					campStatusColor(status), false);
				String count = Integer.toString(findSelectedDungeon()
					.map(dungeon -> dungeon.getCampSpawns(camp.getId()).size()).orElse(0));
				int countWidth = textRenderer.getWidth(count);
				int tagWidth = 0;
				if (camp.isBossZone()) {
					// Boss zone: purple tag before the spawn count
					Text tag = Text.translatable(KEY + "camp.boss_tag");
					tagWidth = textRenderer.getWidth(tag) + 6;
					context.drawText(textRenderer, tag, rowX + rowWidth - countWidth - 4 - tagWidth, rowY + 3,
						BOSS_TAG_COLOR, false);
				}
				boolean enabled = camp.isEnabled();
				UiTheme.drawTrimmed(context, textRenderer, Text.literal(camp.getId()), rowX + 16, rowY + 3,
					rowWidth - 24 - countWidth - tagWidth, enabled ? (selected ? UiTheme.TEXT : 0xFFC8CBD2) : UiTheme.TEXT_DISABLED);
				context.drawText(textRenderer, count, rowX + rowWidth - countWidth - 4, rowY + 3, UiTheme.TEXT_DIM, false);
			},
			camp -> camp.getId().equalsIgnoreCase(selectedCampId),
			camp -> {
				selectedCampId = camp.getId();
				resetConfirmations();
				populateCampFields(camp);
				setFocused(null);
			},
			Text.translatable(KEY + "no_camps"));
		campList.setBounds(spawnListX, contentY + 14, spawnListWidth, bodyBottom - PAD - (contentY + 14));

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
				x, y, z, interval, amount, stats);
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
				updating ? selectedCampId : "", corners[0], corners[1], cooldown, campLootField.getText().trim(),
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
		if (campLootField.getText().trim().equals(previous.defaultLootTable())) {
			campLootField.setText(campFormType.defaultLootTable());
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
		campLootField.setText(camp.getLootTable());
	}

	private void clearCampFields() {
		campIdField.setText("");
		for (TextFieldWidget field : campCornerFields) {
			field.setText("");
		}
		campCooldownField.setText(format(CampDefinition.DEFAULT_COOLDOWN_TICKS / 20.0D));
		setCampFormType(CampDefinition.Type.CAMP);
		campLootField.setText(CampDefinition.DEFAULT_LOOT_TABLE);
	}

	/** True when a camp field holds a value the server would reject for sure. */
	private boolean isCampFieldInvalid(TextFieldWidget field) {
		String text = field.getText().trim();
		if (text.isEmpty()) {
			return false;
		}
		if (field == campLootField) {
			return Identifier.tryParse(text) == null;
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
		for (TextFieldWidget field : statFields.values()) {
			field.setText("");
		}
		customNameField.setText("");
	}

	private void resetConfirmations() {
		confirmDungeonDelete = false;
		confirmSpawnDelete = false;
		confirmMineDelete = false;
		confirmCampDelete = false;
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

	/** Mobs of the dungeonmanager namespace (entities with attributes, so projectiles are left out), sorted by id. */
	private static List<Identifier> modMobIds() {
		List<Identifier> ids = new ArrayList<>();
		for (Identifier id : Registries.ENTITY_TYPE.getIds()) {
			if (DungeonManager.MOD_ID.equals(id.getNamespace())) {
				EntityType<?> type = Registries.ENTITY_TYPE.get(id);
				if (DefaultAttributeRegistry.hasDefinitionFor(type)) {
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

	private boolean areSuggestionsVisible() {
		return findSelectedDungeon().isPresent() && formTab == FormTab.GENERAL && entityIdField.isVisible()
			&& entityIdField.isFocused() && !suggestionsDismissed && !entitySuggestions.isEmpty();
	}

	/** Recomputes the suggestions when the entity text changes (typing reopens a closed list). */
	private void updateEntitySuggestions() {
		String text = entityIdField.getText();
		if (!text.equals(lastEntityText)) {
			lastEntityText = text;
			suggestionsDismissed = false;
			entitySuggestions = computeEntitySuggestions();
			int current = entitySuggestions.indexOf(Identifier.tryParse(text.trim()));
			suggestionIndex = Math.max(0, current);
			suggestionScroll = 0;
		}
		if (!entityIdField.isFocused()) {
			// Leaving the field closes the list; it opens again the next time the field is focused.
			suggestionsDismissed = false;
		}
		ensureSuggestionVisible();
		// Grey completion of the highlighted id while typing its beginning.
		String typed = text.trim();
		String suggestion = null;
		if (areSuggestionsVisible() && !typed.isEmpty() && !isEntityIdValid()) {
			String id = entitySuggestions.get(suggestionIndex).toString();
			if (id.startsWith(typed) && entityIdField.getCursor() == text.length()) {
				suggestion = id.substring(typed.length());
			}
		}
		entityIdField.setSuggestion(suggestion);
	}

	private int suggestionRows() {
		int listY = entityIdField.getY() - 4 + FIELD_HEIGHT;
		int fit = (bodyBottom - 2 - listY) / SUGGESTION_ROW_HEIGHT;
		return Math.max(1, Math.min(Math.min(MAX_SUGGESTION_ROWS, fit), entitySuggestions.size()));
	}

	private void ensureSuggestionVisible() {
		int rows = suggestionRows();
		if (suggestionIndex < suggestionScroll) {
			suggestionScroll = suggestionIndex;
		} else if (suggestionIndex >= suggestionScroll + rows) {
			suggestionScroll = suggestionIndex - rows + 1;
		}
		suggestionScroll = Math.max(0, Math.min(suggestionScroll, entitySuggestions.size() - rows));
	}

	private void acceptSuggestion(int index) {
		if (index < 0 || index >= entitySuggestions.size()) {
			return;
		}
		entityIdField.setText(entitySuggestions.get(index).toString());
		entityIdField.setCursorToEnd();
		lastEntityText = entityIdField.getText();
		suggestionsDismissed = true;
	}

	/** Index of the suggestion row under the mouse, or -1. */
	private int suggestionAt(double mouseX, double mouseY) {
		if (!areSuggestionsVisible()) {
			return -1;
		}
		int x = entityIdField.getX() - 4;
		int y = entityIdField.getY() - 4 + FIELD_HEIGHT;
		int width = entityIdField.getWidth() + 8;
		int rows = suggestionRows();
		if (mouseX < x || mouseX >= x + width || mouseY < y || mouseY >= y + rows * SUGGESTION_ROW_HEIGHT) {
			return -1;
		}
		return suggestionScroll + (int) ((mouseY - y) / SUGGESTION_ROW_HEIGHT);
	}

	private void renderEntitySuggestions(DrawContext context, int mouseX, int mouseY) {
		if (!areSuggestionsVisible()) {
			return;
		}
		int x = entityIdField.getX() - 4;
		int y = entityIdField.getY() - 4 + FIELD_HEIGHT;
		int width = entityIdField.getWidth() + 8;
		int rows = suggestionRows();
		context.getMatrices().push();
		context.getMatrices().translate(0.0F, 0.0F, 300.0F);
		UiTheme.panel(context, x, y - 1, width, rows * SUGGESTION_ROW_HEIGHT + 2, 0xFF17181C, UiTheme.ACCENT_DARK);
		int hovered = suggestionAt(mouseX, mouseY);
		for (int row = 0; row < rows; row++) {
			int index = suggestionScroll + row;
			Identifier id = entitySuggestions.get(index);
			int rowY = y + row * SUGGESTION_ROW_HEIGHT;
			if (index == suggestionIndex) {
				context.fill(x + 1, rowY, x + width - 1, rowY + SUGGESTION_ROW_HEIGHT, UiTheme.ROW_SELECTED);
			} else if (index == hovered) {
				context.fill(x + 1, rowY, x + width - 1, rowY + SUGGESTION_ROW_HEIGHT, UiTheme.ROW_HOVER);
			}
			String path = id.getPath();
			int pathWidth = textRenderer.getWidth(path);
			Text name = Text.translatable(Registries.ENTITY_TYPE.get(id).getTranslationKey());
			boolean showPath = pathWidth + 40 < width;
			UiTheme.drawTrimmed(context, textRenderer, name, x + 4, rowY + 2,
				width - 8 - (showPath ? pathWidth + 6 : 0), UiTheme.TEXT);
			if (showPath) {
				context.drawText(textRenderer, path, x + width - 4 - pathWidth, rowY + 2, UiTheme.TEXT_DIM, false);
			}
		}
		if (entitySuggestions.size() > rows) {
			// Scroll indicator
			int trackHeight = rows * SUGGESTION_ROW_HEIGHT;
			int thumbHeight = Math.max(4, trackHeight * rows / entitySuggestions.size());
			int thumbY = y + (trackHeight - thumbHeight) * suggestionScroll / (entitySuggestions.size() - rows);
			context.fill(x + width - 3, thumbY, x + width - 1, thumbY + thumbHeight, UiTheme.BORDER_LIGHT);
		}
		context.getMatrices().pop();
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
		if (minesSection || campsSection) {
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
			spawnsSectionButton.setMessage(sectionLabel("section.spawns", dungeon.getSpawns().size(), spawnsSectionButton));
			minesSectionButton.setMessage(sectionLabel("section.mines", dungeon.getMines().size(), minesSectionButton));
			campsSectionButton.setMessage(sectionLabel("section.camps", dungeon.getCamps().size(), campsSectionButton));
		});
		spawnsSectionButton.setHighlighted(section == Section.SPAWNS);
		minesSectionButton.setHighlighted(section == Section.MINES);
		campsSectionButton.setHighlighted(section == Section.CAMPS);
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
		BlockPos[] corners = minesSection ? mineFormCorners() : campsSection ? campFormCorners() : null;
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
		updateEntitySuggestions();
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
		renderEntitySuggestions(context, mouseX, mouseY);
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
		UiTheme.panel(context, spawnListX - 1, contentY + 13, spawnListWidth + 2, bodyBottom - PAD - contentY - 12,
			UiTheme.PANEL_DARK, UiTheme.BORDER);
		context.fill(formX - 5, contentY, formX - 4, bodyBottom - PAD, UiTheme.BORDER);
		if (section == Section.MINES) {
			mineList.setItems(dungeon.getMines());
			mineList.render(context, textRenderer, mouseX, mouseY);
			renderMineForm(context);
			return;
		}
		if (section == Section.CAMPS) {
			campList.setItems(dungeon.getCamps());
			campList.render(context, textRenderer, mouseX, mouseY);
			renderCampForm(context);
			return;
		}
		spawnList.setItems(dungeon.getSpawns());
		spawnList.render(context, textRenderer, mouseX, mouseY);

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
		UiTheme.drawTrimmed(context, textRenderer, intervalHint, formX + labelWidth + 54, row + 3 * ROW_STEP,
			formWidth - labelWidth - 54, UiTheme.TEXT_DIM);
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
			formX, row + 4 * ROW_STEP, STAT_LABEL_WIDTH - 3, UiTheme.TEXT_DIM);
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
					|| (field == spawnCampField && isSpawnCampInvalid())) {
				border = UiTheme.ERROR;
			}
			UiTheme.panel(context, x, y, width, FIELD_HEIGHT, 0xFF121317, border);
		}
	}

	// ------------------------------------------------------------------ input

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		// The suggestion list is drawn over other widgets, so it gets the click first.
		int suggestion = suggestionAt(mouseX, mouseY);
		if (suggestion >= 0) {
			if (button == 0) {
				acceptSuggestion(suggestion);
			}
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
		return findSelectedDungeon().isPresent() && currentList().mouseClicked(mouseX, mouseY);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
		if (suggestionAt(mouseX, mouseY) >= 0) {
			int maxScroll = Math.max(0, entitySuggestions.size() - suggestionRows());
			suggestionScroll = Math.max(0, Math.min(maxScroll, suggestionScroll - (int) Math.signum(amount)));
			suggestionIndex = Math.max(suggestionScroll, Math.min(suggestionIndex, suggestionScroll + suggestionRows() - 1));
			return true;
		}
		if (dungeonList.mouseScrolled(mouseX, mouseY, amount)) {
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
			case CAMPS -> campList;
			default -> spawnList;
		};
	}

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		if (areSuggestionsVisible()) {
			switch (keyCode) {
				case GLFW.GLFW_KEY_DOWN -> {
					suggestionIndex = (suggestionIndex + 1) % entitySuggestions.size();
					ensureSuggestionVisible();
					return true;
				}
				case GLFW.GLFW_KEY_UP -> {
					suggestionIndex = (suggestionIndex - 1 + entitySuggestions.size()) % entitySuggestions.size();
					ensureSuggestionVisible();
					return true;
				}
				case GLFW.GLFW_KEY_TAB, GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
					acceptSuggestion(suggestionIndex);
					return true;
				}
				case GLFW.GLFW_KEY_ESCAPE -> {
					// Closes the list, not the screen.
					suggestionsDismissed = true;
					return true;
				}
				default -> {
				}
			}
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
