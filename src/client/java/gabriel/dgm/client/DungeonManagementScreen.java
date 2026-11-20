package gabriel.dgm.client;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import gabriel.dgm.client.ui.FlatButton;
import gabriel.dgm.client.ui.ScrollList;
import gabriel.dgm.client.ui.UiTheme;
import gabriel.dgm.model.DungeonDefinition;
import gabriel.dgm.model.SpawnDefinition;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

/**
 * Dungeon management GUI. Two views share the right-hand panel:
 * <ul>
 *   <li><b>Spawns</b>, when a dungeon is selected in the sidebar;</li>
 *   <li><b>New dungeon</b>, when none is selected (corner selection + name).</li>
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

	private enum StatusKind { NEUTRAL, SUCCESS, ERROR }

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

	private final List<TextFieldWidget> framedFields = new ArrayList<>();
	private final List<FlatButton> spawnViewButtons = new ArrayList<>();
	private final List<FlatButton> createViewButtons = new ArrayList<>();
	private final List<TextFieldWidget> spawnViewFields = new ArrayList<>();
	private final List<TextFieldWidget> createViewFields = new ArrayList<>();

	private ScrollList<DungeonDefinition> dungeonList;
	private ScrollList<SpawnDefinition> spawnList;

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
	private FlatButton highlightButton;
	private FlatButton deleteDungeonButton;
	private FlatButton saveSpawnButton;
	private FlatButton toggleSpawnButton;
	private FlatButton removeSpawnButton;

	private boolean confirmDungeonDelete;
	private boolean confirmSpawnDelete;

	public DungeonManagementScreen() {
		super(Text.translatable(KEY + "title"));
	}

	public static void updateServerState(List<DungeonDefinition> dungeons, BlockPos pos1, BlockPos pos2,
			String dimension, boolean success, String message) {
		serverDungeons = List.copyOf(dungeons);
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
		if (findDungeon(selectedDungeonName).isEmpty()) {
			selectDungeonStatic("");
		} else if (findSelectedSpawn().isEmpty()) {
			selectedSpawnId = "";
		}
	}

	private static void selectDungeonStatic(String name) {
		selectedDungeonName = name;
		selectedSpawnId = "";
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
		initCreateView();

		SpawnHighlightRenderer.selectDungeon(selectedDungeonName);
		findSelectedSpawn().ifPresentOrElse(this::populateSpawnFields, this::clearSpawnFields);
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
	}

	private void initSidebar() {
		int x = panelX + 4;
		int width = sidebarWidth - 8;
		int buttonY = bodyBottom - PAD - FIELD_HEIGHT;
		addDrawableChild(new FlatButton(x, buttonY, width, FIELD_HEIGHT,
			Text.translatable(KEY + "new_dungeon"), button -> {
				selectDungeonStatic("");
				resetConfirmations();
				setFocused(null);
			}, FlatButton.Style.NORMAL));

		dungeonList = new ScrollList<>(
			(context, dungeon, rowX, rowY, rowWidth, selected, hovered) -> {
				String count = Integer.toString(dungeon.getSpawns().size());
				int countWidth = textRenderer.getWidth(count);
				UiTheme.drawTrimmed(context, textRenderer, Text.literal(dungeon.getName()), rowX + 6, rowY + 3,
					rowWidth - countWidth - 14, selected ? UiTheme.TEXT : 0xFFC8CBD2);
				context.drawText(textRenderer, count, rowX + rowWidth - countWidth - 4, rowY + 3, UiTheme.TEXT_DIM, false);
			},
			dungeon -> dungeon.getName().equalsIgnoreCase(selectedDungeonName),
			dungeon -> {
				selectDungeonStatic(dungeon.getName());
				spawnList.resetScroll();
				resetConfirmations();
				clearSpawnFields();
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
	}

	private void initSpawnView() {
		spawnListX = detailX + PAD;
		spawnListWidth = Math.max(80, Math.min(130, detailWidth * 30 / 100));
		formX = spawnListX + spawnListWidth + 8;
		formWidth = detailX + detailWidth - PAD - formX;
		labelWidth = 50;
		int fieldX = formX + labelWidth;
		int fieldWidth = formWidth - labelWidth;

		FlatButton newSpawn = addDrawableChild(new FlatButton(spawnListX + spawnListWidth - 14, contentY - 2, 14, 12,
			Text.literal("+"), button -> {
				selectedSpawnId = "";
				resetConfirmations();
				clearSpawnFields();
				setFocused(spawnIdField);
			}, FlatButton.Style.NORMAL));
		spawnViewButtons.add(newSpawn);

		spawnList = new ScrollList<>(
			(context, spawn, rowX, rowY, rowWidth, selected, hovered) -> {
				boolean enabled = spawn.isEnabled();
				context.drawText(textRenderer, enabled ? "●" : "○", rowX + 6, rowY + 3,
					enabled ? UiTheme.SUCCESS : UiTheme.TEXT_DISABLED, false);
				UiTheme.drawTrimmed(context, textRenderer, Text.literal(spawn.getId()), rowX + 16, rowY + 3, rowWidth - 20,
					enabled ? (selected ? UiTheme.TEXT : 0xFFC8CBD2) : UiTheme.TEXT_DISABLED);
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

		int row = contentY;
		spawnIdField = spawnField(fieldX, row, fieldWidth, 32);
		row += ROW_STEP;
		entityIdField = spawnField(fieldX, row, fieldWidth, 256);
		row += ROW_STEP;
		int hereWidth = 40;
		int coordWidth = (fieldWidth - hereWidth - 12) / 3;
		spawnXField = spawnField(fieldX, row, coordWidth, 16);
		spawnYField = spawnField(fieldX + coordWidth + 4, row, coordWidth, 16);
		spawnZField = spawnField(fieldX + 2 * (coordWidth + 4), row, coordWidth, 16);
		spawnViewButtons.add(addDrawableChild(new FlatButton(fieldX + fieldWidth - hereWidth, row, hereWidth, FIELD_HEIGHT,
			Text.translatable(KEY + "here"), button -> fillWithPlayerPosition(spawnXField, spawnYField, spawnZField, true),
			FlatButton.Style.NORMAL)));
		row += ROW_STEP;
		intervalField = spawnField(fieldX, row, 48, 8);
		row += ROW_STEP;
		amountField = spawnField(fieldX, row, 48, 2);
		row += ROW_STEP + 4;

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
			boolean updating = findSelectedSpawn().isPresent();
			String spawnId = spawnIdField.getText().trim();
			DungeonClientNetworking.sendAction(updating ? "update_spawn" : "add_spawn", selectedDungeonName, spawnId,
				entityIdField.getText().trim(), updating ? selectedSpawnId : "", x, y, z, interval, amount);
			pendingSpawnSelection = spawnId;
			resetConfirmations();
		} catch (NumberFormatException exception) {
			setLocalStatus(Text.translatable(KEY + "error.spawn_numbers"), StatusKind.ERROR);
		}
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
	}

	private void resetConfirmations() {
		confirmDungeonDelete = false;
		confirmSpawnDelete = false;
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

	private Text highlightText() {
		return Text.translatable(KEY + (SpawnHighlightRenderer.isEnabled() ? "highlight.on" : "highlight.off"));
	}

	private boolean isEntityIdValid() {
		Identifier id = Identifier.tryParse(entityIdField.getText().trim());
		return id != null && Registries.ENTITY_TYPE.containsId(id);
	}

	/** Accepts "30", "2.5" or "2,5". */
	private static double parseSeconds(String text) {
		double seconds = Double.parseDouble(text.trim().replace(',', '.'));
		if (!Double.isFinite(seconds)) {
			throw new NumberFormatException("Not a finite number");
		}
		return seconds;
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
		for (TextFieldWidget field : spawnViewFields) {
			field.setVisible(spawnView);
		}
		for (FlatButton button : createViewButtons) {
			button.visible = !spawnView;
		}
		for (TextFieldWidget field : createViewFields) {
			field.setVisible(!spawnView);
		}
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
	}

	private void renderSpawnView(DrawContext context, DungeonDefinition dungeon, int mouseX, int mouseY) {
		int x = detailX + PAD;
		int headerRight = highlightButton.getX() - 6;
		UiTheme.drawTrimmed(context, textRenderer, Text.literal(dungeon.getName()), x, bodyY + 6, headerRight - x, UiTheme.TEXT);
		int sizeX = dungeon.getMaxX() - dungeon.getMinX() + 1;
		int sizeY = dungeon.getMaxY() - dungeon.getMinY() + 1;
		int sizeZ = dungeon.getMaxZ() - dungeon.getMinZ() + 1;
		Text info = Text.literal(shortDimension(dungeon.getDimension()) + " · " + sizeX + "×" + sizeY + "×" + sizeZ
			+ " · (" + dungeon.getMinX() + ", " + dungeon.getMinY() + ", " + dungeon.getMinZ() + ") → ("
			+ dungeon.getMaxX() + ", " + dungeon.getMaxY() + ", " + dungeon.getMaxZ() + ")");
		UiTheme.drawTrimmed(context, textRenderer, info, x, bodyY + 18, headerRight - x, UiTheme.TEXT_DIM);
		context.fill(detailX, bodyY + HEADER_HEIGHT, detailX + detailWidth, bodyY + HEADER_HEIGHT + 1, UiTheme.BORDER);

		// Spawn list
		UiTheme.caption(context, textRenderer, Text.translatable(KEY + "spawns", dungeon.getSpawns().size()), spawnListX, contentY);
		UiTheme.panel(context, spawnListX - 1, contentY + 13, spawnListWidth + 2, bodyBottom - PAD - contentY - 12,
			UiTheme.PANEL_DARK, UiTheme.BORDER);
		spawnList.setItems(dungeon.getSpawns());
		spawnList.render(context, textRenderer, mouseX, mouseY);
		context.fill(formX - 5, contentY, formX - 4, bodyBottom - PAD, UiTheme.BORDER);

		// Form labels
		int row = contentY + 4;
		label(context, "spawn.id", formX, row);
		label(context, "spawn.entity", formX, row + ROW_STEP);
		label(context, "spawn.position", formX, row + 2 * ROW_STEP);
		label(context, "spawn.interval", formX, row + 3 * ROW_STEP);
		label(context, "spawn.amount", formX, row + 4 * ROW_STEP);
		Text intervalHint = Text.translatable(KEY + "seconds");
		try {
			long seconds = Math.round(parseSeconds(intervalField.getText()));
			if (seconds >= 60) {
				intervalHint = Text.translatable(KEY + "seconds_equals", humanDuration(seconds));
			}
		} catch (NumberFormatException ignored) {
			// Invalid input is reported on save.
		}
		UiTheme.drawTrimmed(context, textRenderer, intervalHint, formX + labelWidth + 54, row + 3 * ROW_STEP,
			formWidth - labelWidth - 54, UiTheme.TEXT_DIM);
		context.drawText(textRenderer, Text.translatable(KEY + "spawn.amount_hint"),
			formX + labelWidth + 54, row + 4 * ROW_STEP, UiTheme.TEXT_DIM, false);
		if (!entityIdField.getText().isBlank() && !isEntityIdValid()) {
			UiTheme.drawTrimmed(context, textRenderer, Text.translatable(KEY + "error.entity"),
				formX, row + 5 * ROW_STEP + 22, formWidth, UiTheme.ERROR);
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
			UiTheme.panel(context, x, y, width, FIELD_HEIGHT, 0xFF121317, border);
		}
	}

	// ------------------------------------------------------------------ input

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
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
		return findSelectedDungeon().isPresent() && spawnList.mouseClicked(mouseX, mouseY);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
		if (dungeonList.mouseScrolled(mouseX, mouseY, amount)) {
			return true;
		}
		if (findSelectedDungeon().isPresent() && spawnList.mouseScrolled(mouseX, mouseY, amount)) {
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, amount);
	}

	@Override
	public boolean shouldPause() {
		return false;
	}
}
