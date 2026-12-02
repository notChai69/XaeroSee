package dev.xaeroplayerfilter;

import com.mojang.blaze3d.platform.InputConstants;
import dev.xaeroplayerfilter.PlayerFilters.PlayerRule;
import dev.xaeroplayerfilter.PlayerFilters.Surface;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.component.ResolvableProfile;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

final class PlayerFilterScreen extends Screen {
    private static final int ROW_HEIGHT = 24;
    private static final int SUGGESTION_HEIGHT = 19;
    private static final int SUGGESTION_ROWS = 5;
    private final Screen parent;
    private final List<Row> visibleRows = new ArrayList<>();
    private final Map<String, ResolvableProfile> skinProfiles = new HashMap<>();
    private EditBox input;
    private List<Suggestion> suggestions = List.of();
    private int suggestionIndex;
    private int firstSuggestion;
    private boolean fromTab;
    private int page;
    private int pageCount;
    private int left;
    private int right;
    private int listTop;
    private String draft = "";
    private Component status = Component.empty();

    private record Row(String name, PlayerInfo info, int y) {}

    record Suggestion(PlayerInfo info, boolean online) {
        String name() {
            return info.getProfile().name();
        }
    }

    PlayerFilterScreen(Screen parent) {
        super(label("title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        clearWidgets();
        visibleRows.clear();
        clearSuggestions();
        int panelWidth = Math.min(width - 20, 420);
        left = (width - panelWidth) / 2;
        right = left + panelWidth;
        int half = panelWidth / 2;

        for (Surface surface : Surface.values()) {
            int x = surface == Surface.MAP ? left : left + half + 2;
            String surfaceKey = surface == Surface.MAP ? "map" : "world";
            var mode = PlayerFilters.mode(surface).name().toLowerCase(Locale.ROOT);
            button(label("mode", label(surfaceKey), label("mode." + mode)), x, 29, half - 2, () -> {
                PlayerFilters.cycleMode(surface);
                saveAndRefresh();
            });
        }

        String distantMode = PlayerFilters.distantModels() ? "on" : "off";
        button(label("distant_models." + distantMode), left, 53, panelWidth, () -> {
            PlayerFilters.toggleDistantModels();
            saveAndRefresh();
        }).setTooltip(Tooltip.create(label("distant_models.tooltip")));

        input = addRenderableWidget(new EditBox(font, left, 79, panelWidth - 70, 20, label("nick")));
        input.setMaxLength(32);
        input.setHint(label("nick"));
        input.setValue(draft);
        input.setResponder(this::updateSuggestions);
        button(label("add"), right - 66, 79, 66, () -> add(draft.strip()));

        var saved = button(label("saved"), left, 105, half - 2, () -> showTab(false));
        var tab = button(label("online"), left + half + 2, 105, half - 2, () -> showTab(true));
        saved.active = fromTab;
        tab.active = !fromTab;

        listTop = 130;
        int rowsPerPage = Math.max(1, (height - listTop - 44) / ROW_HEIGHT);
        var rules = PlayerFilters.players();
        var online = fromTab ? listedPlayers() : List.<PlayerInfo>of();
        int total = fromTab ? online.size() : rules.size();
        pageCount = Math.max(1, (total + rowsPerPage - 1) / rowsPerPage);
        page = Math.min(page, pageCount - 1);
        int first = page * rowsPerPage;
        for (int index = first; index < Math.min(first + rowsPerPage, total); index++) {
            int y = listTop + (index - first) * ROW_HEIGHT;
            if (fromTab) {
                addOnlineRow(online.get(index), y);
            } else {
                addSavedRow(rules.get(index), y);
            }
        }

        int footerY = height - 27;
        button(Component.literal("<"), left, footerY, 25, () -> changePage(-1)).active = page > 0;
        button(Component.literal(">"), left + 30, footerY, 25, () -> changePage(1)).active = page + 1 < pageCount;
        button(Component.translatable("gui.done"), right - 72, footerY, 72, this::onClose);
    }

    private List<PlayerInfo> listedPlayers() {
        if (minecraft.getConnection() == null) {
            return List.of();
        }
        return minecraft.getConnection().getListedOnlinePlayers().stream()
            .filter(info -> minecraft.player == null || !info.getProfile().id().equals(minecraft.player.getUUID()))
            .sorted(Comparator.comparing(info -> info.getProfile().name(), String.CASE_INSENSITIVE_ORDER))
            .toList();
    }

    private void addOnlineRow(PlayerInfo info, int y) {
        String name = info.getProfile().name();
        visibleRows.add(new Row(name, info, y));
        boolean exists = PlayerFilters.contains(name);
        button(label(exists ? "added" : "add"), right - 66, y + 2, 64, () -> add(name)).active = !exists;
    }

    private void addSavedRow(PlayerRule rule, int y) {
        var connection = minecraft.getConnection();
        var info = connection == null ? null : connection.getPlayerInfoIgnoreCase(rule.name());
        visibleRows.add(new Row(rule.name(), info, y));
        toggleButton(rule, Surface.MAP, "map", right - 157, y);
        toggleButton(rule, Surface.WORLD, "world", right - 90, y);
        var remove = button(Component.literal("×"), right - 23, y + 2, 21, () -> {
            PlayerFilters.remove(rule.name());
            saveAndRefresh();
        });
        remove.setTooltip(Tooltip.create(label("remove", rule.name())));
    }

    private void toggleButton(PlayerRule rule, Surface surface, String surfaceKey, int x, int y) {
        Component title = label(surfaceKey);
        boolean included = rule.includes(surface);
        Component message = Component.empty().append(title).append(included ? " ✓" : " —");
        var toggle = button(message, x, y + 2, 64, () -> {
            PlayerFilters.toggle(rule, surface);
            saveAndRefresh();
        });
        toggle.setTooltip(Tooltip.create(label(included ? "included" : "excluded", title, rule.name())));
    }

    private Button button(Component text, int x, int y, int width, Runnable action) {
        return addRenderableWidget(Button.builder(text, ignored -> action.run()).bounds(x, y, width, 20).build());
    }

    private void add(String name) {
        if (!PlayerFilters.validName(name)) {
            status = label("invalid");
            return;
        }
        if (!PlayerFilters.add(name)) {
            status = label("duplicate", name);
            return;
        }
        if (name.equalsIgnoreCase(draft.strip())) {
            draft = "";
        }
        saveAndRefresh();
    }

    private void saveAndRefresh() {
        status = PlayerFilters.save() ? Component.empty() : label("save_error");
        init();
    }

    private void showTab(boolean online) {
        fromTab = online;
        page = 0;
        init();
    }

    private void changePage(int direction) {
        page += direction;
        init();
    }

    private void updateSuggestions(String value) {
        draft = value;
        clearSuggestions();
        var connection = minecraft.getConnection();
        if (connection != null && !value.isBlank()) {
            UUID self = minecraft.player == null ? null : minecraft.player.getUUID();
            suggestions = matchingPlayers(value, connection.getListedOnlinePlayers(), connection.getSeenPlayers().values(), self);
        }
    }

    static List<Suggestion> matchingPlayers(String value, Collection<PlayerInfo> online, Collection<PlayerInfo> seen, UUID self) {
        String query = value.strip().toLowerCase(Locale.ROOT);
        if (query.isEmpty()) {
            return List.of();
        }
        var matches = new ArrayList<Suggestion>();
        var names = new HashSet<String>();
        addMatches(matches, names, online, true, query, self);
        addMatches(matches, names, seen, false, query, self);
        matches.sort(Comparator.comparing((Suggestion match) -> !match.online())
            .thenComparing(match -> !match.name().toLowerCase(Locale.ROOT).startsWith(query))
            .thenComparing(Suggestion::name, String.CASE_INSENSITIVE_ORDER));
        return matches;
    }

    private static void addMatches(List<Suggestion> matches, Set<String> names, Collection<PlayerInfo> players,
                                   boolean online, String query, UUID self) {
        for (PlayerInfo player : players) {
            var profile = player.getProfile();
            String name = profile.name().toLowerCase(Locale.ROOT);
            if (name.contains(query) && PlayerFilters.validName(profile.name()) && !PlayerFilters.contains(name)
                && !profile.id().equals(self) && names.add(name)) {
                matches.add(new Suggestion(player, online));
            }
        }
    }

    private void clearSuggestions() {
        suggestions = List.of();
        suggestionIndex = 0;
        firstSuggestion = 0;
    }

    private boolean suggestionsVisible() {
        return input.isFocused() && !suggestions.isEmpty();
    }

    private int suggestionTop() {
        return input.getY() + input.getHeight() + 2;
    }

    private int suggestionRows() {
        int available = Math.max(1, (height - suggestionTop() - 4) / SUGGESTION_HEIGHT);
        return Math.min(suggestions.size(), Math.min(available, SUGGESTION_ROWS));
    }

    private int suggestionAt(double x, double y) {
        if (!suggestionsVisible() || x < input.getX() || x >= input.getX() + input.getWidth()) {
            return -1;
        }
        double offset = y - suggestionTop();
        return offset >= 0 && offset < suggestionRows() * SUGGESTION_HEIGHT
            ? firstSuggestion + (int) offset / SUGGESTION_HEIGHT : -1;
    }

    private void moveSuggestion(int direction) {
        suggestionIndex = Math.clamp(suggestionIndex + direction, 0, suggestions.size() - 1);
        firstSuggestion = Math.clamp(firstSuggestion, Math.max(0, suggestionIndex - suggestionRows() + 1), suggestionIndex);
    }

    private void completeSuggestion(int index) {
        String name = suggestions.get(index).name();
        input.setValue(name);
        clearSuggestions();
    }

    @Override
    public boolean keyPressed(KeyEvent key) {
        if (suggestionsVisible()) {
            if (key.isUp() || key.isDown()) {
                moveSuggestion(key.isUp() ? -1 : 1);
                return true;
            }
            if (key.isConfirmation() || (key.key() == InputConstants.KEY_TAB && !key.hasShiftDown())) {
                completeSuggestion(suggestionIndex);
                return true;
            }
            if (key.isEscape()) {
                clearSuggestions();
                return true;
            }
        }
        if (input.isFocused() && key.isConfirmation()) {
            add(draft.strip());
            setInitialFocus(input);
            return true;
        }
        return super.keyPressed(key);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        int index = suggestionAt(event.x(), event.y());
        if (index >= 0) {
            if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
                completeSuggestion(index);
            }
            return true;
        }
        if (!input.isMouseOver(event.x(), event.y())) {
            clearSuggestions();
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (suggestionAt(x, y) >= 0 && vertical != 0) {
            int rows = suggestionRows();
            firstSuggestion = Math.clamp(firstSuggestion + (vertical < 0 ? 1 : -1), 0, suggestions.size() - rows);
            suggestionIndex = Math.clamp(suggestionIndex, firstSuggestion, firstSuggestion + rows - 1);
            return true;
        }
        return super.mouseScrolled(x, y, horizontal, vertical);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(0, 0, width, height, 0xE810151E);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        graphics.centeredText(font, title, width / 2, 13, 0xFFFFFFFF);
        for (Row row : visibleRows) {
            graphics.fill(left, row.y() + 1, right, row.y() + ROW_HEIGHT - 1, 0xFF222B39);
            if (row.info() != null) {
                PlayerFaceExtractor.extractRenderState(graphics, row.info().getSkin(), left + 4, row.y() + 4, 16);
            } else {
                var profile = skinProfiles.computeIfAbsent(row.name(), ResolvableProfile::createUnresolved);
                PlayerFaceExtractor.extractRenderState(graphics, profile, left + 4, row.y() + 4, 16);
            }
            int nameWidth = right - left - (fromTab ? 95 : 184);
            graphics.text(font, font.plainSubstrByWidth(row.name(), nameWidth), left + 26, row.y() + 8, 0xFFFFFFFF);
        }
        if (visibleRows.isEmpty()) {
            graphics.centeredText(font, label(fromTab ? "online.empty" : "saved.empty"), width / 2, listTop + 9, 0xFFBCC9DB);
        }
        graphics.text(font, status, left, height - 39, 0xFFFFAD9F);
        graphics.text(font, (page + 1) + " / " + pageCount, left + 64, height - 21, 0xFFBCC9DB);
        int hoveredSuggestion = suggestionAt(mouseX, mouseY);
        super.extractRenderState(graphics, hoveredSuggestion < 0 ? mouseX : -1, hoveredSuggestion < 0 ? mouseY : -1, delta);
        if (suggestionsVisible()) {
            extractSuggestions(graphics, hoveredSuggestion);
        }
    }

    private void extractSuggestions(GuiGraphicsExtractor graphics, int hovered) {
        graphics.nextStratum();
        int x = input.getX();
        int endX = x + input.getWidth();
        int top = suggestionTop();
        int rows = suggestionRows();
        graphics.fill(x - 1, top - 1, endX + 1, top + rows * SUGGESTION_HEIGHT + 1, 0xFF6A809F);
        int active = hovered < 0 ? suggestionIndex : hovered;
        for (int row = 0; row < rows; row++) {
            int index = firstSuggestion + row;
            Suggestion suggestion = suggestions.get(index);
            int y = top + row * SUGGESTION_HEIGHT;
            graphics.fill(x, y, endX, y + SUGGESTION_HEIGHT, index == active ? 0xFF344D70 : 0xFF1B2431);
            PlayerFaceExtractor.extractRenderState(graphics, suggestion.info().getSkin(), x + 4, y + 3, 13);
            Component source = label(suggestion.online() ? "suggestion.online" : "suggestion.seen");
            int sourceX = endX - font.width(source) - 5;
            graphics.text(font, font.plainSubstrByWidth(suggestion.name(), Math.max(0, sourceX - x - 27)),
                x + 22, y + 5, 0xFFFFFFFF);
            graphics.text(font, source, sourceX, y + 5, suggestion.online() ? 0xFF9FE2B1 : 0xFFBCC9DB);
        }
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private static Component label(String key, Object... args) {
        return Component.translatable("xaeroplayerfilter." + key, args);
    }
}
