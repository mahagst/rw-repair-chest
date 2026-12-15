package de.mahagst.risingworld.repairchest.oz;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import de.mahagst.risingworld.repairchest.RepairPricing;
import de.mahagst.risingworld.repairchest.RepairService;
import de.omegazirkel.risingworld.tools.ui.BasePlayerPluginSettingsPanel;
import de.omegazirkel.risingworld.tools.ui.OZUIElement;
import de.omegazirkel.risingworld.tools.ui.PlayerPluginSettings;
import de.omegazirkel.risingworld.tools.ui.PlayerPluginSettingsOverlay;
import de.omegazirkel.risingworld.tools.ui.theme.UITheme;
import net.risingworld.api.assets.TextureAsset;
import net.risingworld.api.definitions.Definitions;
import net.risingworld.api.definitions.Items;
import net.risingworld.api.objects.Player;
import net.risingworld.api.ui.UIElement;
import net.risingworld.api.ui.UILabel;
import net.risingworld.api.ui.UIScrollView;
import net.risingworld.api.ui.UITarget;
import net.risingworld.api.ui.style.Align;
import net.risingworld.api.ui.style.DisplayStyle;
import net.risingworld.api.ui.style.FlexDirection;
import net.risingworld.api.ui.style.Justify;
import net.risingworld.api.ui.style.Pivot;
import net.risingworld.api.ui.style.ScaleMode;
import net.risingworld.api.ui.style.TextAnchor;
import net.risingworld.api.ui.style.Unit;
import net.risingworld.api.utils.ItemData;

/**
 * Optional OZ Tools panel under Einstellungen. Loaded via reflection so the core
 * plugin stays usable without OZ on the server.
 * <p>
 * Each whitelist item is an accordion block: a header row plus, when expanded,
 * a separate inset recipe panel. Gold fee, amount, add/remove and full-price-only
 * save immediately to settings.json (amounts via input popup). Colors use the
 * server-wide {@link UITheme} roles so Appearance theme switches apply after reopen.
 */
public final class OzWhitelistUi extends PlayerPluginSettings {
	private static final String OZ_OVERLAY_ATTRIBUTE = "tools.ui.overlay";
	private static final float RECIPE_ICON_SLOT = 24f;
	private static final float RECIPE_AMOUNT_WIDTH = 56f;
	private static final float RECIPE_NAME_WIDTH = 140f;
	private static final float RECIPE_FULL_WIDTH = 32f;
	private static final float RECIPE_ACTION_WIDTH = 64f;
	private static final float RECIPE_COL_GAP = 4f;
	/** Fixed name column so list Remove/Add chips share one vertical edge. */
	private static final float LIST_NAME_WIDTH = 160f;
	private static final float LIST_TOGGLE_WIDTH = 22f;
	private static final float LIST_ACTION_WIDTH = 72f;

	/** Cleanup from {@link PlayerPluginSettingsOverlay#registerScopedPlayerPluginSettings}; null when inactive. */
	private static volatile Runnable unregisterHook;

	private final RepairService service;
	private final Set<String> expanded = new HashSet<>();
	private String lastStatus;

	private OzWhitelistUi(String pluginName, String version, RepairService service) {
		this.pluginLabel = pluginName;
		this.pluginVersion = version;
		this.service = service;
	}

	public static void register(String pluginName, String version, RepairService service) {
		if (unregisterHook != null) {
			return;
		}
		unregisterHook = PlayerPluginSettingsOverlay.registerScopedPlayerPluginSettings(
				new OzWhitelistUi(pluginName, version, service));
		System.out.println("[RepairChest] OZ settings UI registered (Einstellungen tab)");
	}

	public static void unregister() {
		Runnable hook = unregisterHook;
		unregisterHook = null;
		if (hook == null) {
			return;
		}
		hook.run();
		System.out.println("[RepairChest] OZ settings UI unregistered");
	}

	private static boolean isLive() {
		return unregisterHook != null;
	}

	@Override
	public BasePlayerPluginSettingsPanel createPlayerPluginSettingsUIElement(Player uiPlayer) {
		return new Panel(uiPlayer, this);
	}

	private static final class Panel extends BasePlayerPluginSettingsPanel {
		private final Player player;
		private final OzWhitelistUi ui;

		private Panel(Player player, OzWhitelistUi ui) {
			super(player, ui.pluginLabel);
			this.player = player;
			this.ui = ui;
		}

		@Override
		protected void redrawContent() {
			flexWrapper.removeAllChilds();
			hideHorizontalScroll(settingsContainer);
			if (!isLive()) {
				return;
			}
			OZUIElement body = fullWidthColumn();
			if (!ui.service.isAllowed(player)) {
				body.addChild(line("Admins only", 18f));
				flexWrapper.addChild(body);
				return;
			}
			body.addChild(sectionTitle("Repair fee", 0f));
			if (ui.lastStatus != null && !ui.lastStatus.isBlank()) {
				body.addChild(line(ui.lastStatus, 14f));
			}
			body.addChild(goldFeeRow());
			body.addChild(sectionTitle("Repairable items", 14f));
			body.addChild(buildAccordionList());
			flexWrapper.addChild(body);
		}

		private OZUIElement buildAccordionList() {
			OZUIElement list = fullWidthColumn();
			for (String name : ui.service.settings().whitelist()) {
				list.addChild(itemBlock(name));
			}
			list.addChild(addBar());
			return list;
		}

		private OZUIElement goldFeeRow() {
			var settings = ui.service.settings();
			Items.ItemDefinition gold = Definitions.getItemDefinition(settings.goldItemName());
			OZUIElement row = flexRow(32f);
			row.style.justifyContent.set(Justify.FlexStart);
			row.style.borderBottomWidth.set(1f);
			row.style.borderBottomColor.set(theme("separator.secondary", 0x5E4A25FF));
			row.addChild(itemIcon(gold, 24f));
			UILabel name = new UILabel(displayName(gold, settings.goldItemName()));
			name.setFontSize(13f);
			name.setFontColor(theme("text.primary", 0xF4F0E6FF));
			name.style.flexShrink.set(0f);
			name.style.marginLeft.set(6f, Unit.Pixel);
			name.style.marginRight.set(10f, Unit.Pixel);
			row.addChild(name);
			row.addChild(valueChip("x" + settings.goldFee(), 72f, 24f,
					() -> editGoldFee(settings.goldFee())));
			return row;
		}

		private void editGoldFee(int current) {
			if (!isLive() || !ui.service.isAllowed(player)) {
				return;
			}
			player.showInputMessageBox("Gold fee", "Gold bars charged for every repair (0 = none).",
					String.valueOf(current), this::onGoldFeeEntered);
		}

		private void onGoldFeeEntered(String text) {
			if (!isLive() || text == null) {
				return;
			}
			int fee;
			try {
				fee = Integer.parseInt(text.trim());
			} catch (NumberFormatException e) {
				ui.lastStatus = "Gold fee must be a whole number";
				redrawContent();
				return;
			}
			ui.lastStatus = ui.service.setGoldFee(fee);
			redrawContent();
		}

		private OZUIElement itemBlock(String name) {
			boolean open = ui.expanded.contains(name);
			OZUIElement block = fullWidthColumn();
			block.addChild(itemHeader(name, open));
			if (open) {
				block.addChild(recipePanel(name));
			}
			return block;
		}

		private OZUIElement itemHeader(String name, boolean open) {
			Items.ItemDefinition def = Definitions.getItemDefinition(name);
			OZUIElement row = flexRow(32f);
			row.style.justifyContent.set(Justify.FlexStart);
			row.style.borderBottomWidth.set(1f);
			row.style.borderBottomColor.set(theme("separator.secondary", 0x5E4A25FF));
			row.addChild(expandToggle(name, open));
			row.addChild(itemIcon(def, 24f));
			row.addChild(listNameCol(displayName(def, name)));
			row.addChild(listActionChip("Remove", true, () -> removeItem(name)));
			return row;
		}

		private OZUIElement recipePanel(String itemName) {
			OZUIElement panel = fullWidthColumn();
			UITheme.applyBackground(panel, "settings.groupBackground", 0x0F0E0ACC);
			panel.style.marginLeft.set(8f, Unit.Pixel);
			panel.style.marginTop.set(1f, Unit.Pixel);
			panel.style.marginBottom.set(4f, Unit.Pixel);
			panel.style.paddingLeft.set(6f, Unit.Pixel);
			panel.style.paddingRight.set(6f, Unit.Pixel);
			panel.style.paddingTop.set(2f, Unit.Pixel);
			panel.style.paddingBottom.set(2f, Unit.Pixel);
			panel.style.borderLeftWidth.set(3f);
			panel.style.borderLeftColor.set(theme("settings.groupBorder", 0xD7AE55AA));
			panel.addChild(recipeHeaderRow());
			List<RepairPricing.Need> mats = RepairPricing.rawRecipeIngredients(itemName, ui.service.settings());
			if (mats.isEmpty()) {
				panel.addChild(recipePlaceholder());
			} else {
				for (RepairPricing.Need need : mats) {
					panel.addChild(recipeLine(itemName, need));
				}
			}
			panel.addChild(addIngredientBar(itemName));
			return panel;
		}

		private static OZUIElement recipeHeaderRow() {
			OZUIElement row = recipeLineRow();
			row.addChild(col(RECIPE_AMOUNT_WIDTH, cellLabel("Amount", 11f)));
			row.addChild(col(RECIPE_ICON_SLOT, null));
			row.addChild(col(RECIPE_NAME_WIDTH, cellLabel("Name", 11f)));
			row.addChild(col(RECIPE_FULL_WIDTH, cellLabel("Full", 11f)));
			row.addChild(col(RECIPE_ACTION_WIDTH, cellLabel("Action", 11f)));
			return row;
		}

		private OZUIElement recipeLine(String target, RepairPricing.Need need) {
			Items.ItemDefinition def = need.group() == null && need.typeId() > 0
					? Definitions.getItemDefinition(need.typeId())
					: null;
			String amount = "x" + need.amount() + (need.consume() ? "" : " (tool)");
			boolean editable = need.group() == null && need.typeId() > 0;
			String itemName = need.label();
			OZUIElement row = recipeLineRow();
			if (editable) {
				row.addChild(col(RECIPE_AMOUNT_WIDTH, amountButton(target, itemName, need.amount(), amount)));
			} else {
				row.addChild(col(RECIPE_AMOUNT_WIDTH, cellLabel(amount, 12f)));
			}
			row.addChild(col(RECIPE_ICON_SLOT, itemIcon(def, 18f)));
			row.addChild(col(RECIPE_NAME_WIDTH, cellLabel(displayName(def, need.label()), 12f)));
			if (editable) {
				row.addChild(col(RECIPE_FULL_WIDTH, fullToggle(need.fullPriceOnly(),
						() -> toggleFullPriceOnly(target, itemName, !need.fullPriceOnly()))));
				row.addChild(col(RECIPE_ACTION_WIDTH, recipeButton("Remove", true,
						() -> removeIngredient(target, itemName))));
			} else {
				row.addChild(col(RECIPE_FULL_WIDTH, null));
				row.addChild(col(RECIPE_ACTION_WIDTH, null));
			}
			return row;
		}

		private static OZUIElement recipePlaceholder() {
			OZUIElement row = recipeLineRow();
			row.addChild(col(RECIPE_AMOUNT_WIDTH, null));
			row.addChild(col(RECIPE_ICON_SLOT, null));
			row.addChild(col(RECIPE_NAME_WIDTH, cellLabel("No usable crafting recipe", 12f)));
			row.addChild(col(RECIPE_FULL_WIDTH, null));
			row.addChild(col(RECIPE_ACTION_WIDTH, null));
			return row;
		}

		private static OZUIElement recipeLineRow() {
			OZUIElement row = flexRow(24f);
			row.style.justifyContent.set(Justify.FlexStart);
			return row;
		}

		private OZUIElement addIngredientBar(String target) {
			OZUIElement row = recipeLineRow();
			row.addChild(col(RECIPE_AMOUNT_WIDTH, null));
			row.addChild(col(RECIPE_ICON_SLOT, null));
			row.addChild(col(RECIPE_NAME_WIDTH, cellLabel("Add ingredient", 12f)));
			row.addChild(col(RECIPE_FULL_WIDTH, null));
			row.addChild(col(RECIPE_ACTION_WIDTH, recipeButton("Add", false, () -> pickIngredient(target))));
			return row;
		}

		/** Fixed-width column so header and rows share the same grid. */
		private static OZUIElement col(float width, UIElement child) {
			OZUIElement cell = new OZUIElement();
			cell.style.width.set(width, Unit.Pixel);
			cell.style.minWidth.set(width, Unit.Pixel);
			cell.style.maxWidth.set(width, Unit.Pixel);
			cell.style.height.set(22f, Unit.Pixel);
			cell.style.flexShrink.set(0f);
			cell.style.flexGrow.set(0f);
			cell.style.marginRight.set(RECIPE_COL_GAP, Unit.Pixel);
			cell.style.display.set(DisplayStyle.Flex);
			cell.style.flexDirection.set(FlexDirection.Row);
			cell.style.alignItems.set(Align.Center);
			cell.style.justifyContent.set(Justify.FlexStart);
			if (child != null) {
				child.style.flexShrink.set(0f);
				cell.addChild(child);
			}
			return cell;
		}

		private static UILabel cellLabel(String text, float size) {
			UILabel label = new UILabel(text);
			label.setFontSize(size);
			label.setFontColor(theme("text.muted", 0xC8C0B2FF));
			return label;
		}

		private OZUIElement fullToggle(boolean on, Runnable action) {
			int bg = on
					? theme("switch.positiveActive", 0x1D4D2AFF)
					: theme("switch.positiveInactive", 0x182F20FF);
			return recipeChip(on ? "x" : "-", bg, theme("button.primary.text", 0xF4F0E6FF),
					RECIPE_FULL_WIDTH, 20f, action);
		}

		private OZUIElement recipeButton(String text, boolean danger, Runnable action) {
			if (danger) {
				return recipeChip(text, theme("button.negative.background", 0xCC3333FF),
						theme("button.negative.text", 0xFFFFFFFF), RECIPE_ACTION_WIDTH, 20f, action);
			}
			return recipeChip(text, theme("button.positive.background", 0x269F59FF),
					theme("button.positive.text", 0xFFFFFFFF), RECIPE_ACTION_WIDTH, 20f, action);
		}

		private static OZUIElement recipeChip(String text, int background, int foreground, float width, float height,
				Runnable action) {
			OZUIElement btn = new OZUIElement();
			btn.setSize(width, height, false);
			btn.setPivot(Pivot.UpperLeft);
			btn.style.width.set(width, Unit.Pixel);
			btn.style.height.set(height, Unit.Pixel);
			btn.style.flexShrink.set(0f);
			btn.setBackgroundColor(background);
			btn.setClickable(true);
			btn.setClickAction(event -> action.run());
			UILabel label = new UILabel(text);
			label.setFontSize(height >= 24f ? 12f : 11f);
			label.setFontColor(foreground);
			label.setTextAlign(TextAnchor.MiddleCenter);
			label.setPivot(Pivot.MiddleCenter);
			label.setSize(width, height, false);
			label.setPosition(50f, 50f, true);
			btn.addChild(label);
			return btn;
		}

		private OZUIElement amountButton(String target, String itemName, int current, String text) {
			return valueChip(text, RECIPE_AMOUNT_WIDTH, 20f, () -> editAmount(target, itemName, current));
		}

		/** Clickable amount / fee chip with a solid background so it reads as editable. */
		private static OZUIElement valueChip(String text, float width, float height, Runnable action) {
			return recipeChip(text, theme("button.primary.background", 0x201B13D8),
					theme("button.primary.text", 0xF4F0E6FF), width, height, action);
		}

		private void editAmount(String target, String itemName, int current) {
			if (!isLive() || !ui.service.isAllowed(player)) {
				return;
			}
			player.showInputMessageBox("Amount", "Repair amount for this ingredient.", String.valueOf(current),
					text -> onAmountEntered(target, itemName, text));
		}

		private void onAmountEntered(String target, String itemName, String text) {
			if (!isLive() || text == null) {
				return;
			}
			int amount;
			try {
				amount = Integer.parseInt(text.trim());
			} catch (NumberFormatException e) {
				ui.lastStatus = "Amount must be a whole number";
				redrawContent();
				return;
			}
			String err = ui.service.setIngredientAmount(target, itemName, amount);
			ui.lastStatus = err;
			redrawContent();
		}

		private void toggleFullPriceOnly(String target, String itemName, boolean fullPriceOnly) {
			if (!isLive() || !ui.service.isAllowed(player)) {
				return;
			}
			ui.lastStatus = ui.service.setIngredientFullPriceOnly(target, itemName, fullPriceOnly);
			redrawContent();
		}

		private void removeIngredient(String target, String itemName) {
			if (!isLive() || !ui.service.isAllowed(player)) {
				return;
			}
			ui.lastStatus = ui.service.removeIngredient(target, itemName);
			redrawContent();
		}

		private void pickIngredient(String target) {
			if (!isLive() || !ui.service.isAllowed(player)) {
				return;
			}
			player.showItemSelectionMenu(true, false, false, false, item -> onIngredientPicked(target, item));
		}

		private void onIngredientPicked(String target, ItemData item) {
			if (!isLive()) {
				return;
			}
			if (item != null) {
				Items.ItemDefinition def = item.getItemDefinition();
				if (def == null || def.name == null || def.name.isBlank()) {
					ui.lastStatus = "Unknown item";
				} else {
					ui.lastStatus = ui.service.addIngredient(target, def.name);
				}
			}
			reopenSettings();
		}

		private OZUIElement addBar() {
			OZUIElement row = flexRow(32f);
			row.style.justifyContent.set(Justify.FlexStart);
			row.addChild(listLeadingSpacer());
			row.addChild(listNameCol("Add item"));
			row.addChild(listActionChip("Add", false, this::pickItem));
			return row;
		}

		/** Same leading width as toggle + icon so Add lines up with Remove. */
		private static OZUIElement listLeadingSpacer() {
			OZUIElement spacer = new OZUIElement();
			float width = LIST_TOGGLE_WIDTH + 24f;
			spacer.style.width.set(width, Unit.Pixel);
			spacer.style.minWidth.set(width, Unit.Pixel);
			spacer.style.height.set(22f, Unit.Pixel);
			spacer.style.flexShrink.set(0f);
			return spacer;
		}

		private static OZUIElement listNameCol(String text) {
			OZUIElement cell = new OZUIElement();
			cell.style.width.set(LIST_NAME_WIDTH, Unit.Pixel);
			cell.style.minWidth.set(LIST_NAME_WIDTH, Unit.Pixel);
			cell.style.maxWidth.set(LIST_NAME_WIDTH, Unit.Pixel);
			cell.style.height.set(24f, Unit.Pixel);
			cell.style.flexShrink.set(0f);
			cell.style.marginLeft.set(6f, Unit.Pixel);
			cell.style.marginRight.set(8f, Unit.Pixel);
			cell.style.display.set(DisplayStyle.Flex);
			cell.style.flexDirection.set(FlexDirection.Row);
			cell.style.alignItems.set(Align.Center);
			UILabel label = new UILabel(text);
			label.setFontSize(13f);
			label.setFontColor(theme("text.primary", 0xF4F0E6FF));
			label.style.flexShrink.set(1f);
			label.style.minWidth.set(0f, Unit.Pixel);
			cell.addChild(label);
			return cell;
		}

		private static OZUIElement listActionChip(String text, boolean danger, Runnable action) {
			if (danger) {
				return recipeChip(text, theme("button.negative.background", 0xCC3333FF),
						theme("button.negative.text", 0xFFFFFFFF), LIST_ACTION_WIDTH, 24f, action);
			}
			return recipeChip(text, theme("button.positive.background", 0x269F59FF),
					theme("button.positive.text", 0xFFFFFFFF), LIST_ACTION_WIDTH, 24f, action);
		}

		private OZUIElement expandToggle(String name, boolean open) {
			OZUIElement btn = new OZUIElement();
			btn.setSize(22f, 22f, false);
			btn.style.flexShrink.set(0f);
			btn.setClickable(true);
			btn.setClickAction(event -> toggleExpand(name));
			UILabel arrow = new UILabel(open ? "v" : ">");
			arrow.setFontSize(14f);
			arrow.setFontColor(theme("text.accent", 0xF2C766FF));
			arrow.setTextAlign(TextAnchor.MiddleCenter);
			arrow.style.width.set(22f, Unit.Pixel);
			arrow.style.height.set(22f, Unit.Pixel);
			btn.addChild(arrow);
			return btn;
		}

		/** Shared OZ palette; missing roles keep the oz-default fallback. */
		private static int theme(String role, int fallback) {
			return UITheme.color(role, fallback);
		}

		private void toggleExpand(String name) {
			if (!isLive() || !ui.service.isAllowed(player)) {
				return;
			}
			if (!ui.expanded.add(name)) {
				ui.expanded.remove(name);
			}
			redrawContent();
		}

		private static void hideHorizontalScroll(UIScrollView scroll) {
			if (scroll != null) {
				scroll.setHorizontalScrollerVisibility(UIScrollView.ScrollerVisibility.Hidden);
			}
		}

		private void pickItem() {
			if (!isLive() || !ui.service.isAllowed(player)) {
				return;
			}
			player.showItemSelectionMenu(true, false, false, false, this::onItemPicked);
		}

		private void onItemPicked(ItemData item) {
			if (!isLive()) {
				return;
			}
			if (item != null) {
				Items.ItemDefinition def = item.getItemDefinition();
				if (def == null || def.durability <= 0) {
					ui.lastStatus = "Item has no durability";
				} else {
					ui.lastStatus = ui.service.addRepairable(item.getName());
				}
			}
			reopenSettings();
		}

		private void removeItem(String name) {
			if (!isLive() || !ui.service.isAllowed(player)) {
				return;
			}
			ui.lastStatus = ui.service.removeRepairable(name);
			ui.expanded.remove(name);
			redrawContent();
		}

		private void reopenSettings() {
			Object existing = player.getAttribute(OZ_OVERLAY_ATTRIBUTE);
			if (existing instanceof UIElement old) {
				player.removeUIElement(old);
			}
			PlayerPluginSettingsOverlay overlay = new PlayerPluginSettingsOverlay(player);
			selectPlugin(overlay, ui.pluginLabel);
			player.addUIElement(overlay, UITarget.Modal);
			player.setAttribute(OZ_OVERLAY_ATTRIBUTE, overlay);
		}

		private static void selectPlugin(PlayerPluginSettingsOverlay overlay, String pluginName) {
			try {
				var field = PlayerPluginSettingsOverlay.class.getDeclaredField("selectedPlugin");
				field.setAccessible(true);
				field.set(overlay, pluginName);
				overlay.updateUI();
			} catch (ReflectiveOperationException e) {
				System.out.println("[RepairChest] Could not restore RepairChest settings tab: " + e.getMessage());
			}
		}

		private String displayName(Items.ItemDefinition def, String fallback) {
			if (def == null) {
				return fallback;
			}
			String lang = player.getLanguage();
			if (lang == null || lang.isBlank()) {
				lang = player.getSystemLanguage();
			}
			String localized = lang == null ? null : def.getLocalizedName(lang);
			if (localized == null || localized.isBlank()) {
				return def.name != null ? def.name : fallback;
			}
			return localized;
		}

		private static UIElement itemIcon(Items.ItemDefinition def, float size) {
			UIElement icon = new UIElement();
			icon.style.width.set(size, Unit.Pixel);
			icon.style.height.set(size, Unit.Pixel);
			icon.style.flexShrink.set(0f);
			if (def != null) {
				TextureAsset texture = def.getIcon(0);
				if (texture != null) {
					icon.style.backgroundImage.set(texture);
					icon.style.backgroundImageScaleMode.set(ScaleMode.ScaleToFit);
				}
			}
			return icon;
		}

		private static OZUIElement flexRow(float minHeight) {
			OZUIElement row = new OZUIElement();
			row.style.width.set(100f, Unit.Percent);
			row.style.minHeight.set(minHeight, Unit.Pixel);
			row.style.display.set(DisplayStyle.Flex);
			row.style.flexDirection.set(FlexDirection.Row);
			row.style.alignItems.set(Align.Center);
			row.style.paddingLeft.set(2f, Unit.Pixel);
			row.style.paddingRight.set(2f, Unit.Pixel);
			return row;
		}

		private static OZUIElement fullWidthColumn() {
			OZUIElement box = new OZUIElement();
			box.style.width.set(100f, Unit.Percent);
			box.style.display.set(DisplayStyle.Flex);
			box.style.flexDirection.set(FlexDirection.Column);
			return box;
		}

		private static UILabel line(String text, float size) {
			UILabel label = new UILabel(text);
			label.setFontSize(size);
			label.setFontColor(theme("text.primary", 0xF4F0E6FF));
			label.style.width.set(100f, Unit.Percent);
			label.style.minHeight.set(size + 6f, Unit.Pixel);
			return label;
		}

		private static UILabel sectionTitle(String text, float marginTop) {
			UILabel label = line(text, 18f);
			if (marginTop > 0f) {
				label.style.marginTop.set(marginTop, Unit.Pixel);
			}
			label.style.marginBottom.set(4f, Unit.Pixel);
			return label;
		}
	}
}
