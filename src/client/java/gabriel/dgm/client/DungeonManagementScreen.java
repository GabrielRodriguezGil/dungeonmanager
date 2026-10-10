package gabriel.dgm.client;

import java.util.List;
import java.util.Optional;

import gabriel.dgm.model.DungeonDefinition;
import gabriel.dgm.model.SpawnDefinition;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;

public class DungeonManagementScreen extends Screen {
	private static List<DungeonDefinition> serverDungeons = List.of();
	private static BlockPos serverPos1;
	private static BlockPos serverPos2;
	private static String selectionDimension = "";
	private static String statusMessage = "Connecting to server...";

	private TextFieldWidget dungeonNameField;
	private TextFieldWidget spawnIdField;
	private TextFieldWidget entityIdField;
	private TextFieldWidget xField;
	private TextFieldWidget yField;
	private TextFieldWidget zField;
	private TextFieldWidget intervalField;
	private TextFieldWidget amountField;
	private String selectedDungeonName = "";
	private String selectedSpawnId = "";
	private boolean confirmDungeonDelete;
	private boolean confirmSpawnDelete;
	private int dungeonScroll;
	private int spawnScroll;
	private ButtonWidget dungeonDeleteButton;
	private ButtonWidget spawnDeleteButton;

	public DungeonManagementScreen() {
		super(Text.literal("Dungeon Manager"));
	}

	public static void updateServerState(List<DungeonDefinition> dungeons, BlockPos pos1, BlockPos pos2,
			String dimension, String message) {
		serverDungeons = List.copyOf(dungeons);
		serverPos1 = pos1;
		serverPos2 = pos2;
		selectionDimension = dimension;
		statusMessage = message;
		SpawnHighlightRenderer.updateDungeons(dungeons);
	}

	@Override
	protected void init() {
		int left = 8;
		int right = Math.max(140, Math.min(this.width - 180, this.width / 2 - 155));
		dungeonNameField = addDrawableChild(new TextFieldWidget(textRenderer, right, 26, 84, 20, Text.literal("Dungeon name")));
		dungeonNameField.setMaxLength(32);
		spawnIdField = addDrawableChild(new TextFieldWidget(textRenderer, right, 54, 66, 20, Text.literal("Spawn ID")));
		spawnIdField.setMaxLength(32);
		entityIdField = addDrawableChild(new TextFieldWidget(textRenderer, right + 72, 54, Math.max(70, Math.min(124, this.width - right - 80)), 20, Text.literal("Entity ID")));
		entityIdField.setMaxLength(256);
		xField = addDrawableChild(new TextFieldWidget(textRenderer, right, 80, 40, 20, Text.literal("X")));
		yField = addDrawableChild(new TextFieldWidget(textRenderer, right + 44, 80, 40, 20, Text.literal("Y")));
		zField = addDrawableChild(new TextFieldWidget(textRenderer, right + 88, 80, 40, 20, Text.literal("Z")));
		intervalField = addDrawableChild(new TextFieldWidget(textRenderer, right, 106, 74, 20, Text.literal("Ticks")));
		amountField = addDrawableChild(new TextFieldWidget(textRenderer, right + 80, 106, 52, 20, Text.literal("Amount")));
		intervalField.setText("200");
		amountField.setText("1");
		addDrawableChild(ButtonWidget.builder(Text.literal("Here"), button -> {
			if (client != null && client.player != null) {
				BlockPos position = client.player.getBlockPos();
				xField.setText(Double.toString(position.getX() + 0.5D));
				yField.setText(Double.toString(position.getY() + 0.5D));
				zField.setText(Double.toString(position.getZ() + 0.5D));
			}
		}).dimensions(right + 132, 80, 42, 20).build());

		addDrawableChild(ButtonWidget.builder(Text.literal("Create"), button -> {
			DungeonClientNetworking.sendAction("create", dungeonNameField.getText(), "", "", 0, 0, 0, 0, 0);
			confirmDungeonDelete = false;
		}).dimensions(right + 90, 26, 52, 20).build());
		addDrawableChild(ButtonWidget.builder(Text.literal("Set pos1"), button ->
			DungeonClientNetworking.sendAction("pos1", "", "", "", 0, 0, 0, 0, 0)).dimensions(left, 54, 64, 20).build());
		addDrawableChild(ButtonWidget.builder(Text.literal("Set pos2"), button ->
			DungeonClientNetworking.sendAction("pos2", "", "", "", 0, 0, 0, 0, 0)).dimensions(left + 68, 54, 64, 20).build());
		addDrawableChild(ButtonWidget.builder(Text.literal("Pos1 XYZ"), button -> sendSelectionCoordinates("pos1_coords"))
			.dimensions(left, 80, 64, 20).build());
		addDrawableChild(ButtonWidget.builder(Text.literal("Pos2 XYZ"), button -> sendSelectionCoordinates("pos2_coords"))
			.dimensions(left + 68, 80, 64, 20).build());
		dungeonDeleteButton = addDrawableChild(ButtonWidget.builder(Text.literal("Delete dungeon"), button -> {
			if (confirmDungeonDelete && !selectedDungeonName.isEmpty()) {
				DungeonClientNetworking.sendAction("delete", selectedDungeonName, "", "", 0, 0, 0, 0, 0);
				selectedDungeonName = "";
				selectedSpawnId = "";
				confirmDungeonDelete = false;
				dungeonDeleteButton.setMessage(Text.literal("Delete dungeon"));
			} else {
				confirmDungeonDelete = true;
				statusMessage = "Click Delete dungeon again to confirm.";
			}
		}).dimensions(left, 106, 132, 20).build());

		addDrawableChild(ButtonWidget.builder(Text.literal("Add spawn"), button -> sendSpawnUpdate("add_spawn"))
			.dimensions(right, 132, 76, 20).build());
		addDrawableChild(ButtonWidget.builder(Text.literal("Save spawn"), button -> sendSpawnUpdate("update_spawn"))
			.dimensions(right + 82, 132, 76, 20).build());
		addDrawableChild(ButtonWidget.builder(Text.literal("Toggle"), button -> {
			if (!selectedDungeonName.isEmpty() && !selectedSpawnId.isEmpty()) {
				DungeonClientNetworking.sendAction("toggle_spawn", selectedDungeonName, selectedSpawnId, "", 0, 0, 0, 0, 0);
			}
		}).dimensions(right, 158, 76, 20).build());
		spawnDeleteButton = addDrawableChild(ButtonWidget.builder(Text.literal("Remove spawn"), button -> {
			if (confirmSpawnDelete && !selectedDungeonName.isEmpty() && !selectedSpawnId.isEmpty()) {
				DungeonClientNetworking.sendAction("remove_spawn", selectedDungeonName, selectedSpawnId, "", 0, 0, 0, 0, 0);
				selectedSpawnId = "";
				confirmSpawnDelete = false;
				spawnDeleteButton.setMessage(Text.literal("Remove spawn"));
			} else {
				confirmSpawnDelete = true;
				statusMessage = "Click Remove spawn again to confirm.";
			}
		}).dimensions(right + 82, 158, 96, 20).build());
		addDrawableChild(ButtonWidget.builder(highlightButtonText(), button -> {
			boolean enabled = SpawnHighlightRenderer.toggle();
			button.setMessage(highlightButtonText());
			statusMessage = enabled
				? "Spawn highlights enabled for the selected dungeon."
				: "Spawn highlights disabled.";
		}).dimensions(right, 184, 180, 20).build());
		addDrawableChild(ButtonWidget.builder(Text.literal("Refresh"), button ->
			DungeonClientNetworking.sendAction("refresh", "", "", "", 0, 0, 0, 0, 0)).dimensions(this.width - 72, 6, 64, 18).build());
		addDrawableChild(ButtonWidget.builder(Text.literal("Close"), button -> close())
			.dimensions(this.width - 72, this.height - 26, 64, 18).build());

		dungeonDeleteButton.setMessage(Text.literal("Delete dungeon"));
		spawnDeleteButton.setMessage(Text.literal("Remove spawn"));
		SpawnHighlightRenderer.selectDungeon(selectedDungeonName);
		findSelectedDungeon().ifPresent(dungeon -> dungeonNameField.setText(dungeon.getName()));
		findSelectedSpawn().ifPresent(this::populateSpawnFields);
		DungeonClientNetworking.sendAction("refresh", "", "", "", 0, 0, 0, 0, 0);
	}

	private void sendSpawnUpdate(String action) {
		if (selectedDungeonName.isEmpty()) {
			statusMessage = "Select a dungeon first.";
			return;
		}
		try {
			double x = Double.parseDouble(xField.getText());
			double y = Double.parseDouble(yField.getText());
			double z = Double.parseDouble(zField.getText());
			int interval = Integer.parseInt(intervalField.getText());
			int amount = Integer.parseInt(amountField.getText());
			String previousSpawnId = action.equals("update_spawn") ? selectedSpawnId : "";
			DungeonClientNetworking.sendAction(action, selectedDungeonName, spawnIdField.getText(),
				entityIdField.getText(), previousSpawnId, x, y, z, interval, amount);
			selectedSpawnId = spawnIdField.getText();
			confirmSpawnDelete = false;
		} catch (NumberFormatException exception) {
			statusMessage = "Enter valid spawn coordinates, ticks, and amount.";
		}
	}

	private void sendSelectionCoordinates(String action) {
		try {
			double x = Double.parseDouble(xField.getText());
			double y = Double.parseDouble(yField.getText());
			double z = Double.parseDouble(zField.getText());
			DungeonClientNetworking.sendAction(action, "", "", "", x, y, z, 0, 0);
		} catch (NumberFormatException exception) {
			statusMessage = "Enter valid X, Y, and Z coordinates first.";
		}
	}

	private Optional<DungeonDefinition> findSelectedDungeon() {
		return serverDungeons.stream()
			.filter(dungeon -> dungeon.getName().equalsIgnoreCase(selectedDungeonName))
			.findFirst();
	}

	private Text highlightButtonText() {
		return Text.literal("Spawn highlights: " + (SpawnHighlightRenderer.isEnabled() ? "ON" : "OFF"));
	}

	private Optional<SpawnDefinition> findSelectedSpawn() {
		return findSelectedDungeon().flatMap(dungeon -> dungeon.getSpawn(selectedSpawnId));
	}

	private void populateSpawnFields(SpawnDefinition spawn) {
		spawnIdField.setText(spawn.getId());
		entityIdField.setText(spawn.getEntityId());
		xField.setText(Double.toString(spawn.getX()));
		yField.setText(Double.toString(spawn.getY()));
		zField.setText(Double.toString(spawn.getZ()));
		intervalField.setText(Integer.toString(spawn.getIntervalTicks()));
		amountField.setText(Integer.toString(spawn.getBatchSize()));
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		if (super.mouseClicked(mouseX, mouseY, button)) {
			return true;
		}
		int left = 8;
		int right = Math.max(140, Math.min(this.width - 180, this.width / 2 - 155));
		if (mouseX >= left && mouseX < left + 132 && mouseY >= 186 && mouseY < this.height - 32) {
			int index = dungeonScroll + (int) ((mouseY - 186) / 14);
			if (index < serverDungeons.size()) {
				DungeonDefinition selected = serverDungeons.get(index);
				selectedDungeonName = selected.getName();
				selectedSpawnId = "";
				dungeonScroll = Math.max(0, dungeonScroll);
				spawnScroll = 0;
				dungeonNameField.setText(selected.getName());
				SpawnHighlightRenderer.selectDungeon(selectedDungeonName);
				confirmDungeonDelete = false;
				confirmSpawnDelete = false;
				dungeonDeleteButton.setMessage(Text.literal("Delete dungeon"));
				spawnDeleteButton.setMessage(Text.literal("Remove spawn"));
				return true;
			}
		}
		if (mouseX >= right && mouseX < this.width - 8 && mouseY >= 255 && mouseY < this.height - 32) {
			Optional<DungeonDefinition> dungeon = findSelectedDungeon();
			if (dungeon.isPresent()) {
				int index = spawnScroll + (int) ((mouseY - 255) / 14);
				if (index < dungeon.get().getSpawns().size()) {
					SpawnDefinition selected = dungeon.get().getSpawns().get(index);
					selectedSpawnId = selected.getId();
					populateSpawnFields(selected);
					confirmSpawnDelete = false;
					spawnDeleteButton.setMessage(Text.literal("Remove spawn"));
					return true;
				}
			}
		}
		return false;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
		int left = 8;
		int right = Math.max(140, Math.min(this.width - 180, this.width / 2 - 155));
		if (mouseX >= left && mouseX < left + 132 && mouseY >= 186) {
			dungeonScroll = clampScroll(dungeonScroll - (int) Math.signum(amount), serverDungeons.size(), this.height - 218);
			return true;
		}
		if (mouseX >= right && mouseX < this.width - 8 && mouseY >= 255) {
			int count = findSelectedDungeon().map(dungeon -> dungeon.getSpawns().size()).orElse(0);
			spawnScroll = clampScroll(spawnScroll - (int) Math.signum(amount), count, this.height - 287);
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, amount);
	}

	private int clampScroll(int offset, int count, int availableHeight) {
		int visibleRows = Math.max(1, availableHeight / 14);
		return Math.max(0, Math.min(offset, count - visibleRows));
	}

	@Override
	public void render(DrawContext context, int mouseX, int mouseY, float delta) {
		renderBackground(context);
		super.render(context, mouseX, mouseY, delta);
		int left = 8;
		int right = Math.max(140, Math.min(this.width - 180, this.width / 2 - 155));
		context.drawCenteredTextWithShadow(textRenderer, getTitle(), this.width / 2, 8, 0xFFFFFFFF);
		context.drawText(textRenderer, "Dungeons", left, 172, 0xFFFFFF, false);
		context.drawText(textRenderer, "Spawn ID", right, 43, 0xAAAAAA, false);
		context.drawText(textRenderer, "Entity registry ID", right + 82, 43, 0xAAAAAA, false);
		context.drawText(textRenderer, "X", right, 70, 0xAAAAAA, false);
		context.drawText(textRenderer, "Y", right + 44, 70, 0xAAAAAA, false);
		context.drawText(textRenderer, "Z", right + 88, 70, 0xAAAAAA, false);
		context.drawText(textRenderer, "Interval (ticks)", right, 96, 0xAAAAAA, false);
		context.drawText(textRenderer, "Amount", right + 84, 96, 0xAAAAAA, false);
		context.drawText(textRenderer, "Pos1: " + (serverPos1 == null ? "unset" : serverPos1.toShortString()), left, 130, 0xCCCCCC, false);
		context.drawText(textRenderer, "Pos2: " + (serverPos2 == null ? "unset" : serverPos2.toShortString()), left, 143, 0xCCCCCC, false);
		if (!selectionDimension.isEmpty()) {
			context.drawText(textRenderer, "Selection: " + selectionDimension, left, 158, 0x888888, false);
		}

		int y = 186;
		for (int index = dungeonScroll; index < serverDungeons.size(); index++) {
			if (y > this.height - 38) {
				break;
			}
			DungeonDefinition dungeon = serverDungeons.get(index);
			int color = dungeon.getName().equalsIgnoreCase(selectedDungeonName) ? 0xFFFF55 : 0xFFFFFF;
			context.drawText(textRenderer, dungeon.getName() + " (" + dungeon.getSpawns().size() + ")", left, y, color, false);
			y += 14;
		}

		context.drawText(textRenderer, "Selected: " + (selectedDungeonName.isEmpty() ? "none" : selectedDungeonName), right, 212, 0xFFFFFF, false);
		Optional<DungeonDefinition> selectedDungeon = findSelectedDungeon();
		if (selectedDungeon.isPresent()) {
			DungeonDefinition dungeon = selectedDungeon.get();
			context.drawText(textRenderer, dungeon.getDimension(), right, 226, 0xAAAAAA, false);
			context.drawText(textRenderer, dungeon.getMinX() + "," + dungeon.getMinY() + "," + dungeon.getMinZ()
				+ " to " + dungeon.getMaxX() + "," + dungeon.getMaxY() + "," + dungeon.getMaxZ(), right, 239, 0xAAAAAA, false);
			int spawnY = 255;
			for (int index = spawnScroll; index < dungeon.getSpawns().size(); index++) {
				if (spawnY > this.height - 38) {
					break;
				}
				SpawnDefinition spawn = dungeon.getSpawns().get(index);
				int color = spawn.getId().equalsIgnoreCase(selectedSpawnId) ? 0xFFFF55 : 0xFFFFFF;
				context.drawText(textRenderer, spawn.getId() + " -> " + spawn.getEntityId()
					+ (spawn.isEnabled() ? " [on]" : " [off]"), right, spawnY, color, false);
				spawnY += 14;
			}
		}
		context.drawText(textRenderer, statusMessage, left, this.height - 38, 0xFFFF55, false);
	}
}
