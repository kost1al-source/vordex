package com.politmod.client.gui;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.politmod.data.FactoryKind;
import com.politmod.integration.MilitaryCatalog;
import com.politmod.network.ModNetwork;
import com.politmod.network.PolitSyncData;
import com.politmod.network.packet.C2SFactoryActionPacket;
import com.politmod.network.packet.C2SRequestSyncPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Dedicated military factory GUI with live 3D vehicle/item preview, search/filter catalog,
 * active production queue, and ready-to-claim warehouse.
 */
public class FactoryScreen extends Screen {
    private static final int COL_PANEL_TOP = 0xFF202636;
    private static final int COL_PANEL_BOT = 0xFF171C28;
    private static final int COL_PANEL_BORDER = 0xFF394258;
    private static final int COL_CARD_BG = 0xFF171C28;
    private static final int COL_CARD_INNER = 0xFF121621;
    private static final int COL_BORDER = 0xFF2D364A;
    private static final int COL_GOLD = 0xFFE5B84B;
    private static final int COL_TEXT = 0xFFF1F5F9;
    private static final int COL_MUTED = 0xFF9AA6BA;
    private static final int COL_DIM = 0xFF7B879B;
    private static final int COL_SUCCESS = 0xFF22C55E;
    private static final int COL_ERROR = 0xFFEF4444;

    private static final int HEADER_H = 34;
    private static final int TOAST_GAP = 7;
    private static final int TOAST_H = 22;

    private PolitSyncData data;
    private final FactoryKind factory;

    private String searchQuery = "";
    private int filterIndex = 0;
    private int catalogScroll = 0;
    private int queueScroll = 0;
    private int bottomTab = 0; // 0 = Queue, 1 = Warehouse
    private int ammoBatchMult = 1; // 1 or 4 for ammo
    private boolean useTreasury = true;

    private List<MilitaryCatalog.CatalogEntry> filteredEntries = List.of();
    @Nullable
    private MilitaryCatalog.CatalogEntry selectedEntry;
    @Nullable
    private ResourceLocation cachedPreviewId;
    @Nullable
    private Entity cachedPreviewEntity;
    private ItemStack cachedPreviewStack = ItemStack.EMPTY;

    private float dragYaw = 35f;
    private float dragPitch = 0f;
    private float previewZoom = 1.0f;
    private boolean draggingPreview = false;

    @Nullable
    private EditBox searchBox;
    private int searchFrameX, searchFrameY, searchFrameW;

    private int panelX, panelY, panelW, panelH;
    private int listX, listY, listW, rowH, maxCatalogRows;
    private int viewX, viewY, viewW, viewH;
    private int bottomY, bottomRowY, bottomRowW, bottomRowH, maxBottomRows;

    @Nullable
    private Component feedbackMessage;
    private boolean feedbackSuccess = true;
    private long feedbackExpiresAt = 0L;
    private int heartbeatTicks = 0;

    public FactoryScreen(PolitSyncData initialData, FactoryKind factory) {
        super(Component.translatable(factory.getTranslationKey()));
        this.data = initialData;
        this.factory = factory;
        boolean canTreasury = initialData.nation != null && initialData.nation.myRole().canClaim();
        this.useTreasury = canTreasury;
        refreshFilteredCatalog();
    }

    public void applySync(PolitSyncData newData, @Nullable Component feedback, boolean success) {
        if (this.searchBox != null) {
            this.searchQuery = this.searchBox.getValue();
        }
        this.data = newData;
        if (feedback != null) {
            this.feedbackMessage = feedback;
            this.feedbackSuccess = success;
            this.feedbackExpiresAt = System.currentTimeMillis() + 5000L;
        }
        if (!newData.hasNation() || newData.nation == null || !newData.nation.hasFactory(factory)) {
            goBackToPolit();
            return;
        }
        this.rebuildWidgets();
    }

    private void goBackToPolit() {
        Minecraft mc = this.minecraft != null ? this.minecraft : Minecraft.getInstance();
        mc.setScreen(new PolitScreen(this.data, 4));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        ModNetwork.CHANNEL.sendToServer(C2SFactoryActionPacket.uiClose());
        super.onClose();
    }

    @Override
    public void tick() {
        super.tick();
        heartbeatTicks++;
        if (heartbeatTicks >= 200) {
            heartbeatTicks = 0;
            ModNetwork.CHANNEL.sendToServer(C2SFactoryActionPacket.uiHeartbeat());
        }
    }

    @Override
    protected void init() {
        super.init();
        refreshFilteredCatalog();

        this.panelW = Math.min(468, this.width - 16);
        this.panelH = Math.min(268, this.height - 20 - TOAST_GAP - TOAST_H);
        int totalH = this.panelH + TOAST_GAP + TOAST_H;
        this.panelX = (this.width - this.panelW) / 2;
        this.panelY = Math.max(6, (this.height - totalH) / 2);

        // Header buttons
        addRenderableWidget(new StyledButton(
                panelX + 8, panelY + 8, 52, 18,
                Component.translatable("politmod.gui.factory.back"), BtnStyle.SLATE,
                b -> goBackToPolit()
        ));
        addRenderableWidget(new StyledButton(
                panelX + panelW - 26, panelY + 8, 18, 18,
                Component.literal("✕"), BtnStyle.RED,
                b -> this.onClose()
        ));
        addRenderableWidget(new StyledButton(
                panelX + panelW - 47, panelY + 8, 18, 18,
                Component.literal("↻"), BtnStyle.SLATE,
                b -> ModNetwork.CHANNEL.sendToServer(new C2SRequestSyncPacket(false))
        ));

        int pad = 8;
        int bodyY = panelY + HEADER_H + 7;
        int bodyH = panelH - HEADER_H - 14;

        int leftX = panelX + pad;
        int leftW = Math.max(150, Math.min(186, panelW * 40 / 100));
        int rightX = leftX + leftW + 7;
        int rightW = panelX + panelW - pad - rightX;

        // Filter pills in Left Catalog Card
        String[] filterLabels = getFilterLabels();
        int fGap = 3;
        int fAreaW = leftW - 14;
        int fW = (fAreaW - fGap * (filterLabels.length - 1)) / filterLabels.length;
        int fY = bodyY + 23;
        for (int i = 0; i < filterLabels.length; i++) {
            final int idx = i;
            addRenderableWidget(new StyledButton(
                    leftX + 7 + i * (fW + fGap), fY, fW, 15,
                    Component.literal(filterLabels[i]),
                    filterIndex == idx ? BtnStyle.TAB_ACTIVE : BtnStyle.TAB_IDLE,
                    b -> {
                        if (this.searchBox != null) {
                            this.searchQuery = this.searchBox.getValue();
                        }
                        this.filterIndex = idx;
                        this.catalogScroll = 0;
                        refreshFilteredCatalog();
                        rebuildWidgets();
                    }
            ));
        }

        // Search box
        this.searchFrameX = leftX + 7;
        this.searchFrameY = bodyY + 41;
        this.searchFrameW = leftW - 14;
        this.searchBox = new EditBox(this.font, this.searchFrameX + 5, this.searchFrameY + 4, this.searchFrameW - 10, 10,
                Component.translatable("politmod.gui.factory.search_hint"));
        this.searchBox.setBordered(false);
        this.searchBox.setMaxLength(40);
        this.searchBox.setTextColor(COL_TEXT);
        this.searchBox.setHint(Component.translatable("politmod.gui.factory.search_hint").withStyle(s -> s.withColor(0xFF6B768B)));
        this.searchBox.setValue(searchQuery);
        this.searchBox.setResponder(text -> {
            if (!text.equals(this.searchQuery)) {
                this.searchQuery = text;
                this.catalogScroll = 0;
                refreshFilteredCatalog();
            }
        });
        addRenderableWidget(this.searchBox);

        this.listX = leftX + 7;
        this.listY = bodyY + 61;
        this.listW = leftW - 14;
        this.rowH = 21;
        int listH = bodyH - 66;
        this.maxCatalogRows = Math.max(1, listH / (rowH + 3));
        clampCatalogScroll();

        // Top-right card: 3D Preview + Order Controls
        int previewCardH = Math.min(126, bodyH * 56 / 100);
        this.viewW = Math.max(106, rightW * 47 / 100);
        this.viewH = previewCardH - 14;
        this.viewX = rightX + 7;
        this.viewY = bodyY + 7;

        int infoX = viewX + viewW + 7;
        int infoW = rightX + rightW - 7 - infoX;

        int btnY = bodyY + previewCardH - 25;
        boolean hasSelection = selectedEntry != null && MilitaryCatalog.isSuperbWarfareLoaded();

        if (factory == FactoryKind.AMMO) {
            int half = (infoW - 4) / 2;
            addRenderableWidget(new StyledButton(
                    infoX, btnY - 20, half, 16,
                    Component.literal("x1"),
                    ammoBatchMult == 1 ? BtnStyle.TAB_ACTIVE : BtnStyle.TAB_IDLE,
                    b -> {
                        this.ammoBatchMult = 1;
                        rebuildWidgets();
                    }
            ));
            addRenderableWidget(new StyledButton(
                    infoX + half + 4, btnY - 20, infoW - half - 4, 16,
                    Component.literal("x4"),
                    ammoBatchMult == 4 ? BtnStyle.TAB_ACTIVE : BtnStyle.TAB_IDLE,
                    b -> {
                        this.ammoBatchMult = 4;
                        rebuildWidgets();
                    }
            ));
        } else if (data.nation != null && data.nation.myRole().canClaim()) {
            addRenderableWidget(new StyledButton(
                    infoX, btnY - 20, infoW, 16,
                    Component.translatable(useTreasury ? "politmod.gui.factory.pay_treasury" : "politmod.gui.factory.pay_wallet"),
                    BtnStyle.SLATE,
                    b -> {
                        this.useTreasury = !this.useTreasury;
                        rebuildWidgets();
                    }
            ));
        }

        StyledButton orderBtn = new StyledButton(
                infoX, btnY, infoW, 19,
                Component.translatable("politmod.gui.factory.order_btn"),
                BtnStyle.GOLD,
                b -> {
                    if (selectedEntry != null) {
                        int mult = factory == FactoryKind.AMMO ? ammoBatchMult : 1;
                        ModNetwork.CHANNEL.sendToServer(C2SFactoryActionPacket.queueOrder(
                                factory, selectedEntry.idString(), mult, useTreasury
                        ));
                    }
                }
        );
        orderBtn.active = hasSelection;
        addRenderableWidget(orderBtn);

        // Bottom-right card: Queue vs Warehouse tabs
        this.bottomY = bodyY + previewCardH + 6;
        int bottomH = bodyH - previewCardH - 6;

        int qCount = data.nation != null ? data.nation.ordersFor(factory).size() : 0;
        int sCount = data.nation != null ? data.nation.storageFor(factory).size() : 0;
        int subW = 68;
        addRenderableWidget(new StyledButton(
                rightX + rightW - subW * 2 - 10, bottomY + 4, subW, 14,
                Component.translatable("politmod.gui.factory.queue_tab", qCount),
                bottomTab == 0 ? BtnStyle.TAB_ACTIVE : BtnStyle.TAB_IDLE,
                b -> {
                    this.bottomTab = 0;
                    this.queueScroll = 0;
                    rebuildWidgets();
                }
        ));
        addRenderableWidget(new StyledButton(
                rightX + rightW - subW - 7, bottomY + 4, subW, 14,
                Component.translatable("politmod.gui.factory.storage_tab", sCount),
                bottomTab == 1 ? BtnStyle.TAB_ACTIVE : BtnStyle.TAB_IDLE,
                b -> {
                    this.bottomTab = 1;
                    this.queueScroll = 0;
                    rebuildWidgets();
                }
        ));

        this.bottomRowY = bottomY + 23;
        this.bottomRowW = rightW - 14;
        this.bottomRowH = 20;
        int areaH = bottomH - 27;
        this.maxBottomRows = Math.max(1, areaH / (bottomRowH + 3));

        if (data.nation != null) {
            if (bottomTab == 0) {
                List<PolitSyncData.ProductionOrderView> orders = data.nation.ordersFor(factory);
                clampQueueScroll(orders.size());
                boolean isOfficer = data.nation.myRole().canClaim();
                String myName = this.minecraft != null && this.minecraft.player != null
                        ? this.minecraft.player.getGameProfile().getName()
                        : "";
                for (int i = 0; i < maxBottomRows && (i + queueScroll) < orders.size(); i++) {
                    PolitSyncData.ProductionOrderView ord = orders.get(i + queueScroll);
                    int ry = bottomRowY + i * (bottomRowH + 3);
                    if (isOfficer || ord.orderedByName().equals(myName)) {
                        addRenderableWidget(new StyledButton(
                                rightX + rightW - 25, ry + 2, 16, 16,
                                Component.literal("✕"), BtnStyle.RED,
                                b -> ModNetwork.CHANNEL.sendToServer(C2SFactoryActionPacket.cancelOrder(ord.orderId()))
                        ));
                    }
                }
            } else {
                List<PolitSyncData.StorageItemView> items = data.nation.storageFor(factory);
                clampQueueScroll(items.size());
                for (int i = 0; i < maxBottomRows && (i + queueScroll) < items.size(); i++) {
                    PolitSyncData.StorageItemView st = items.get(i + queueScroll);
                    int ry = bottomRowY + i * (bottomRowH + 3);
                    int claimAmt = st.isVehicle() ? 1 : Math.min(st.count(), 16);
                    addRenderableWidget(new StyledButton(
                            rightX + rightW - 65, ry + 2, 56, 16,
                            Component.translatable("politmod.gui.factory.claim_btn"), BtnStyle.GREEN,
                            b -> ModNetwork.CHANNEL.sendToServer(C2SFactoryActionPacket.claimOutput(factory, st.entryId(), claimAmt))
                    ));
                }
            }
        }
    }

    private String[] getFilterLabels() {
        return switch (factory) {
            case AMMO -> new String[]{"Все", "Патр", "Снар", "Рак", "Взр"};
            case GROUND_VEHICLE -> new String[]{"Все", "Танк", "БМП", "Авто", "Арт/ПВО"};
            case HELICOPTER -> new String[]{"Все", "SBW", "FCP", "VVP"};
        };
    }

    private void refreshFilteredCatalog() {
        List<MilitaryCatalog.CatalogEntry> all = MilitaryCatalog.getEntries(factory);
        String q = searchQuery == null ? "" : searchQuery.trim().toLowerCase(Locale.ROOT);
        List<MilitaryCatalog.CatalogEntry> out = new ArrayList<>();

        for (MilitaryCatalog.CatalogEntry e : all) {
            if (!matchesFilter(e)) {
                continue;
            }
            if (!q.isEmpty()) {
                String name = e.displayName().getString().toLowerCase(Locale.ROOT);
                String idPath = e.id().getPath().toLowerCase(Locale.ROOT);
                if (!name.contains(q) && !idPath.contains(q)) {
                    continue;
                }
            }
            out.add(e);
        }

        this.filteredEntries = out;
        if (this.selectedEntry == null || !containsEntry(out, this.selectedEntry)) {
            this.selectedEntry = out.isEmpty() ? null : out.get(0);
            updatePreviewCache();
        }
    }

    private static boolean containsEntry(List<MilitaryCatalog.CatalogEntry> list, MilitaryCatalog.CatalogEntry target) {
        for (MilitaryCatalog.CatalogEntry e : list) {
            if (e.id().equals(target.id())) {
                return true;
            }
        }
        return false;
    }

    private boolean matchesFilter(MilitaryCatalog.CatalogEntry e) {
        if (filterIndex == 0) {
            return true;
        }
        return switch (factory) {
            case AMMO -> switch (filterIndex) {
                case 1 -> "BULLETS".equals(e.subCategory());
                case 2 -> "SHELLS".equals(e.subCategory());
                case 3 -> "MISSILES".equals(e.subCategory());
                case 4 -> "EXPLOSIVES".equals(e.subCategory());
                default -> true;
            };
            case GROUND_VEHICLE -> switch (filterIndex) {
                case 1 -> "TANK".equals(e.subCategory());
                case 2 -> "APC".equals(e.subCategory());
                case 3 -> "CAR".equals(e.subCategory());
                case 4 -> "ARTILLERY".equals(e.subCategory()) || "AA".equals(e.subCategory()) || "DEFENSE".equals(e.subCategory());
                default -> true;
            };
            case HELICOPTER -> switch (filterIndex) {
                case 1 -> "superbwarfare".equals(e.namespace());
                case 2 -> "fcp".equals(e.namespace());
                case 3 -> "vvp".equals(e.namespace());
                default -> true;
            };
        };
    }

    private void updatePreviewCache() {
        if (selectedEntry == null) {
            cachedPreviewId = null;
            cachedPreviewEntity = null;
            cachedPreviewStack = ItemStack.EMPTY;
            return;
        }
        if (selectedEntry.id().equals(cachedPreviewId)) {
            return;
        }
        cachedPreviewId = selectedEntry.id();
        cachedPreviewStack = MilitaryCatalog.createDisplayStack(selectedEntry);
        if (selectedEntry.isVehicle() && this.minecraft != null && this.minecraft.level != null) {
            cachedPreviewEntity = MilitaryCatalog.createPreviewEntity(selectedEntry.id(), this.minecraft.level);
        } else {
            cachedPreviewEntity = null;
        }
    }

    private void clampCatalogScroll() {
        int max = Math.max(0, filteredEntries.size() - maxCatalogRows);
        if (catalogScroll > max) catalogScroll = max;
        if (catalogScroll < 0) catalogScroll = 0;
    }

    private void clampQueueScroll(int total) {
        int max = Math.max(0, total - maxBottomRows);
        if (queueScroll > max) queueScroll = max;
        if (queueScroll < 0) queueScroll = 0;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(g);

        GuiPrimitives.fillRoundedRect(g, panelX - 2, panelY - 1, panelW + 4, panelH + 4, 5, 0x8806080D);
        GuiPrimitives.fillRoundedGradient(g, panelX, panelY, panelW, panelH, 4, COL_PANEL_TOP, COL_PANEL_BOT);
        GuiPrimitives.drawRoundedOutline(g, panelX, panelY, panelW, panelH, 4, COL_PANEL_BORDER);
        g.fill(panelX + 1, panelY + HEADER_H, panelX + panelW - 1, panelY + HEADER_H + 1, COL_BORDER);

        renderHeader(g);
        renderBody(g, mouseX, mouseY);
        renderFloatingStatusBar(g);
        super.render(g, mouseX, mouseY, partialTick);
    }

    private void renderHeader(GuiGraphics g) {
        GuiPrimitives.fillRoundedRect(g, panelX + 66, panelY + 11, 8, 12, 2, factory.getAccentColor());
        g.drawString(this.font, Component.translatable(factory.getTranslationKey()), panelX + 79, panelY + 8, COL_GOLD, true);

        long treasury = data.nation != null ? data.nation.treasury() : 0L;
        Component sub = Component.translatable("politmod.gui.factory.header_balances", data.myCoins, treasury);
        g.drawString(this.font, sub, panelX + 79, panelY + 19, COL_MUTED, false);
    }

    private void renderBody(GuiGraphics g, int mouseX, int mouseY) {
        int pad = 8;
        int bodyY = panelY + HEADER_H + 7;
        int bodyH = panelH - HEADER_H - 14;

        int leftX = panelX + pad;
        int leftW = Math.max(150, Math.min(186, panelW * 40 / 100));
        int rightX = leftX + leftW + 7;
        int rightW = panelX + panelW - pad - rightX;

        // Left Catalog Card
        GuiPrimitives.fillRoundedRect(g, leftX, bodyY, leftW, bodyH, 3, COL_CARD_BG);
        GuiPrimitives.drawRoundedOutline(g, leftX, bodyY, leftW, bodyH, 3, COL_BORDER);
        Component catalogTitle = Component.translatable("politmod.gui.factory.catalog", filteredEntries.size());
        g.drawString(this.font, catalogTitle, leftX + 7, bodyY + 7, COL_GOLD, false);
        GuiPrimitives.drawGoldDivider(g, leftX + 7, bodyY + 18, leftW - 14);

        boolean searchFocused = searchBox != null && searchBox.isFocused();
        GuiPrimitives.fillRoundedRect(g, searchFrameX, searchFrameY, searchFrameW, 16, 2, COL_CARD_INNER);
        GuiPrimitives.drawRoundedOutline(g, searchFrameX, searchFrameY, searchFrameW, 16, 2, searchFocused ? COL_GOLD : COL_BORDER);

        if (!MilitaryCatalog.isSuperbWarfareLoaded()) {
            g.drawCenteredString(this.font, Component.translatable("politmod.msg.sbw_missing"), leftX + leftW / 2, listY + 35, COL_ERROR);
        } else if (filteredEntries.isEmpty()) {
            g.drawCenteredString(this.font, Component.translatable("politmod.gui.factory.empty_filter"), leftX + leftW / 2, listY + 35, COL_DIM);
        } else {
            clampCatalogScroll();
            int mult = factory == FactoryKind.AMMO ? ammoBatchMult : 1;
            double nationCostMul = data.nation != null ? data.nation.factoryCostMul() : 1.0D;
            double nationSpeedMul = data.nation != null ? data.nation.factorySpeedMul() : 1.0D;
            for (int i = 0; i < maxCatalogRows && (i + catalogScroll) < filteredEntries.size(); i++) {
                MilitaryCatalog.CatalogEntry entry = filteredEntries.get(i + catalogScroll);
                int ry = listY + i * (rowH + 3);
                boolean isSelected = selectedEntry != null && selectedEntry.id().equals(entry.id());
                boolean hovered = mouseX >= listX && mouseX < listX + listW && mouseY >= ry && mouseY < ry + rowH;

                int bg = isSelected ? 0xFF232D42 : (hovered ? 0xFF1B2233 : COL_CARD_INNER);
                int border = isSelected ? COL_GOLD : (hovered ? 0xFF475569 : COL_BORDER);
                GuiPrimitives.fillRoundedRect(g, listX, ry, listW, rowH, 2, bg);
                GuiPrimitives.drawRoundedOutline(g, listX, ry, listW, rowH, 2, border);

                ItemStack icon = MilitaryCatalog.createDisplayStack(entry);
                if (!icon.isEmpty()) {
                    g.renderItem(icon, listX + 3, ry + 2);
                }

                long cost = MilitaryCatalog.getEffectiveCost(entry, mult, nationCostMul);
                String costTxt = cost + " PC";
                int costW = this.font.width(costTxt);
                g.drawString(this.font, costTxt, listX + listW - costW - 5, ry + 7, 0xFFF2C452, false);

                int availTextW = listW - 24 - costW - 8;
                String name = trimToWidth(entry.displayName().getString(), availTextW);
                g.drawString(this.font, name, listX + 22, ry + 7, isSelected ? COL_TEXT : COL_MUTED, false);
            }
        }

        // Top-Right Card: 3D Preview + Details
        int previewCardH = Math.min(126, bodyH * 56 / 100);
        GuiPrimitives.fillRoundedRect(g, rightX, bodyY, rightW, previewCardH, 3, COL_CARD_BG);
        GuiPrimitives.drawRoundedOutline(g, rightX, bodyY, rightW, previewCardH, 3, COL_BORDER);

        // 3D Viewport Box
        GuiPrimitives.fillRoundedRect(g, viewX, viewY, viewW, viewH, 3, COL_CARD_INNER);
        GuiPrimitives.drawRoundedOutline(g, viewX, viewY, viewW, viewH, 3, COL_BORDER);
        renderPreviewGrid(g);
        render3DPreview(g);
        g.drawString(this.font, "3D", viewX + 5, viewY + 4, 0xFF64748B, false);

        // Info Column next to 3D viewport
        int infoX = viewX + viewW + 7;
        int infoW = rightX + rightW - 7 - infoX;
        if (selectedEntry != null) {
            int mult = factory == FactoryKind.AMMO ? ammoBatchMult : 1;
            double nationCostMul = data.nation != null ? data.nation.factoryCostMul() : 1.0D;
            double nationSpeedMul = data.nation != null ? data.nation.factorySpeedMul() : 1.0D;
            long cost = MilitaryCatalog.getEffectiveCost(selectedEntry, mult, nationCostMul);
            int secs = Math.max(1, MilitaryCatalog.getEffectiveTicks(selectedEntry, mult, nationSpeedMul) / 20);
            int outCount = selectedEntry.batchCount() * mult;

            String title = trimToWidth(selectedEntry.displayName().getString(), infoW);
            g.drawString(this.font, title, infoX, bodyY + 8, COL_TEXT, false);

            String badgeLine = "[" + selectedEntry.modBadge() + "] " + selectedEntry.subCategory();
            g.drawString(this.font, trimToWidth(badgeLine, infoW), infoX, bodyY + 19, factory.getAccentColor(), false);
            GuiPrimitives.drawGoldDivider(g, infoX, bodyY + 30, infoW);

            if (selectedEntry.isVehicle()) {
                g.drawString(this.font, trimToWidth("HP: " + Math.round(selectedEntry.maxHealth()) + "  Мест: " + selectedEntry.seats(), infoW),
                        infoX, bodyY + 35, COL_MUTED, false);
                g.drawString(this.font, trimToWidth("Энерг.: " + formatCompactEnergy(selectedEntry.maxEnergy()), infoW),
                        infoX, bodyY + 46, COL_MUTED, false);
            } else {
                g.drawString(this.font, trimToWidth(Component.translatable("politmod.gui.factory.batch_line", outCount).getString(), infoW),
                        infoX, bodyY + 35, COL_MUTED, false);
            }

            g.drawString(this.font, trimToWidth(Component.translatable("politmod.gui.factory.cost_line", cost).getString(), infoW),
                    infoX, bodyY + 58, 0xFFF2C452, false);
            g.drawString(this.font, trimToWidth(Component.translatable("politmod.gui.factory.time_line", formatDuration(secs)).getString(), infoW),
                    infoX, bodyY + 69, COL_MUTED, false);
        }

        // Bottom-Right Card: Queue & Warehouse
        int bottomH = bodyH - previewCardH - 6;
        GuiPrimitives.fillRoundedRect(g, rightX, bottomY, rightW, bottomH, 3, COL_CARD_BG);
        GuiPrimitives.drawRoundedOutline(g, rightX, bottomY, rightW, bottomH, 3, COL_BORDER);
        g.drawString(this.font,
                Component.translatable(bottomTab == 0 ? "politmod.gui.factory.queue_title" : "politmod.gui.factory.storage_title"),
                rightX + 8, bottomY + 7, COL_GOLD, false);
        GuiPrimitives.drawGoldDivider(g, rightX + 8, bottomY + 18, rightW - 16);

        if (data.nation == null) {
            return;
        }
        if (bottomTab == 0) {
            List<PolitSyncData.ProductionOrderView> orders = data.nation.ordersFor(factory);
            if (orders.isEmpty()) {
                g.drawCenteredString(this.font, Component.translatable("politmod.gui.factory.queue_empty"),
                        rightX + rightW / 2, bottomRowY + 14, COL_DIM);
            } else {
                clampQueueScroll(orders.size());
                for (int i = 0; i < maxBottomRows && (i + queueScroll) < orders.size(); i++) {
                    PolitSyncData.ProductionOrderView ord = orders.get(i + queueScroll);
                    int ry = bottomRowY + i * (bottomRowH + 3);
                    GuiPrimitives.fillRoundedRect(g, rightX + 7, ry, bottomRowW - 22, bottomRowH, 2, COL_CARD_INNER);
                    GuiPrimitives.drawRoundedOutline(g, rightX + 7, ry, bottomRowW - 22, bottomRowH, 2, ord.active() ? COL_GOLD : COL_BORDER);

                    float progress = ord.totalTicks() <= 0 ? 0f : Math.min(1f, (float) ord.progressTicks() / ord.totalTicks());
                    int barMaxW = bottomRowW - 26;
                    int fillW = Math.round(barMaxW * progress);
                    if (fillW > 0 && ord.active()) {
                        g.fill(rightX + 9, ry + bottomRowH - 3, rightX + 9 + fillW, ry + bottomRowH - 1, COL_SUCCESS);
                    }

                    int remSecs = Math.max(0, (ord.totalTicks() - ord.progressTicks() + 19) / 20);
                    String statusTxt = ord.active() ? formatDuration(remSecs) : "в очер.";
                    int stW = this.font.width(statusTxt);
                    g.drawString(this.font, statusTxt, rightX + bottomRowW - 19 - stW, ry + 5, ord.active() ? COL_GOLD : COL_DIM, false);

                    String label = trimToWidth(ord.displayName() + " x" + ord.outputCount(), bottomRowW - 30 - stW);
                    g.drawString(this.font, label, rightX + 12, ry + 5, COL_TEXT, false);
                }
            }
        } else {
            List<PolitSyncData.StorageItemView> items = data.nation.storageFor(factory);
            if (items.isEmpty()) {
                g.drawCenteredString(this.font, Component.translatable("politmod.gui.factory.storage_empty"),
                        rightX + rightW / 2, bottomRowY + 14, COL_DIM);
            } else {
                clampQueueScroll(items.size());
                for (int i = 0; i < maxBottomRows && (i + queueScroll) < items.size(); i++) {
                    PolitSyncData.StorageItemView st = items.get(i + queueScroll);
                    int ry = bottomRowY + i * (bottomRowH + 3);
                    GuiPrimitives.fillRoundedRect(g, rightX + 7, ry, bottomRowW - 62, bottomRowH, 2, COL_CARD_INNER);
                    GuiPrimitives.drawRoundedOutline(g, rightX + 7, ry, bottomRowW - 62, bottomRowH, 2, COL_BORDER);

                    String countStr = "x" + st.count();
                    int cW = this.font.width(countStr);
                    g.drawString(this.font, countStr, rightX + bottomRowW - 60 - cW, ry + 6, COL_SUCCESS, false);
                    String label = trimToWidth(st.displayName(), bottomRowW - 72 - cW);
                    g.drawString(this.font, label, rightX + 12, ry + 6, COL_TEXT, false);
                }
            }
        }
    }

    private void renderPreviewGrid(GuiGraphics g) {
        int midY = viewY + viewH / 2 + 12;
        g.fill(viewX + 6, midY, viewX + viewW - 6, midY + 1, 0x2660A5FA);
        int midX = viewX + viewW / 2;
        g.fill(midX, viewY + 8, midX + 1, viewY + viewH - 8, 0x1E60A5FA);
    }

    private void render3DPreview(GuiGraphics g) {
        if (selectedEntry == null || this.minecraft == null) {
            return;
        }
        updatePreviewCache();
        MilitaryCatalog.markGuiRenderTimestamp();

        float autoYaw = draggingPreview ? 0f : ((System.currentTimeMillis() % 14000L) / 14000.0F) * 360.0F;
        float yaw = autoYaw + dragYaw;

        int centerX = viewX + viewW / 2;
        int centerY = viewY + viewH / 2;

        g.enableScissor(viewX + 1, viewY + 1, viewX + viewW - 1, viewY + viewH - 1);
        try {
            if (selectedEntry.isVehicle() && cachedPreviewEntity != null) {
                float boxSize = Math.max(1.25F, (float) cachedPreviewEntity.getBoundingBox().getSize());
                float scale = (Math.min(viewW, viewH) * 0.58F * previewZoom) / boxSize;

                PoseStack pose = g.pose();
                pose.pushPose();
                try {
                    pose.translate(centerX, centerY + viewH * 0.16F, 80.0F);
                    pose.scale(scale, scale, -scale);
                    pose.mulPose(Axis.XP.rotationDegrees(195.0F + dragPitch));
                    pose.mulPose(Axis.YP.rotationDegrees(yaw));

                    Lighting.setupForEntityInInventory();
                    EntityRenderDispatcher dispatcher = this.minecraft.getEntityRenderDispatcher();
                    dispatcher.setRenderShadow(false);
                    dispatcher.render(cachedPreviewEntity, 0.0D, 0.0D, 0.0D, 0.0F, 1.0F, pose, g.bufferSource(), 15728880);
                    g.flush();
                    dispatcher.setRenderShadow(true);
                } finally {
                    pose.popPose();
                    Lighting.setupFor3DItems();
                }
            } else if (!cachedPreviewStack.isEmpty()) {
                float itemScale = Math.min(viewW, viewH) * 0.52F * previewZoom;
                PoseStack pose = g.pose();
                pose.pushPose();
                try {
                    pose.translate(centerX, centerY, 80.0F);
                    pose.scale(itemScale, -itemScale, itemScale);
                    pose.mulPose(Axis.XP.rotationDegrees(14.0F + dragPitch));
                    pose.mulPose(Axis.YP.rotationDegrees(yaw));

                    Lighting.setupFor3DItems();
                    this.minecraft.getItemRenderer().renderStatic(
                            cachedPreviewStack,
                            ItemDisplayContext.FIXED,
                            15728880,
                            OverlayTexture.NO_OVERLAY,
                            pose,
                            g.bufferSource(),
                            this.minecraft.level,
                            0
                    );
                    g.flush();
                } finally {
                    pose.popPose();
                }
            }
        } catch (Throwable ignored) {
            if (!cachedPreviewStack.isEmpty()) {
                g.renderItem(cachedPreviewStack, centerX - 8, centerY - 8);
            }
        } finally {
            g.disableScissor();
        }
    }

    private void renderFloatingStatusBar(GuiGraphics g) {
        int barY = panelY + panelH + TOAST_GAP;
        GuiPrimitives.fillRoundedRect(g, panelX - 1, barY + 1, panelW + 2, TOAST_H, 4, 0x6606080D);
        GuiPrimitives.fillRoundedRect(g, panelX, barY, panelW, TOAST_H, 3, 0xFF151A25);

        boolean showFeedback = feedbackMessage != null && System.currentTimeMillis() < feedbackExpiresAt;
        int borderCol = showFeedback ? (feedbackSuccess ? 0xFF274A38 : 0xFF5A2A2E) : COL_BORDER;
        GuiPrimitives.drawRoundedOutline(g, panelX, barY, panelW, TOAST_H, 3, borderCol);

        int dotCol = showFeedback ? (feedbackSuccess ? COL_SUCCESS : COL_ERROR) : COL_DIM;
        GuiPrimitives.fillRoundedRect(g, panelX + 10, barY + 9, 4, 4, 1, dotCol);

        if (showFeedback) {
            g.drawString(this.font, feedbackMessage, panelX + 19, barY + 7, feedbackSuccess ? COL_SUCCESS : COL_ERROR, false);
        } else {
            g.drawString(this.font, Component.translatable("politmod.gui.factory.preview_hint"), panelX + 19, barY + 7, COL_DIM, false);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && mouseX >= viewX && mouseX < viewX + viewW && mouseY >= viewY && mouseY < viewY + viewH) {
            draggingPreview = true;
            return true;
        }
        if (button == 0 && mouseX >= listX && mouseX < listX + listW && mouseY >= listY && mouseY < listY + maxCatalogRows * (rowH + 3)) {
            int rel = (int) (mouseY - listY);
            int idx = rel / (rowH + 3);
            int within = rel % (rowH + 3);
            if (within <= rowH && idx >= 0 && (idx + catalogScroll) < filteredEntries.size()) {
                this.selectedEntry = filteredEntries.get(idx + catalogScroll);
                updatePreviewCache();
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0) {
            draggingPreview = false;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (draggingPreview && button == 0) {
            this.dragYaw += (float) dragX * 1.4F;
            this.dragPitch = Math.max(-45.0F, Math.min(45.0F, this.dragPitch + (float) dragY * 0.8F));
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (delta != 0) {
            if (mouseX >= viewX && mouseX < viewX + viewW && mouseY >= viewY && mouseY < viewY + viewH) {
                this.previewZoom = Math.max(0.55F, Math.min(2.2F, this.previewZoom + (delta > 0 ? 0.12F : -0.12F)));
                return true;
            }
            int step = delta > 0 ? -1 : 1;
            if (mouseX < viewX) {
                int old = catalogScroll;
                catalogScroll += step;
                clampCatalogScroll();
                if (catalogScroll != old) {
                    return true;
                }
            } else {
                int old = queueScroll;
                queueScroll += step;
                int total = data.nation == null ? 0 : (bottomTab == 0 ? data.nation.ordersFor(factory).size() : data.nation.storageFor(factory).size());
                clampQueueScroll(total);
                if (queueScroll != old) {
                    rebuildWidgets();
                    return true;
                }
            }
        }
        return super.mouseScrolled(mouseX, mouseY, delta);
    }

    private String trimToWidth(String text, int maxW) {
        if (maxW <= 8) {
            return "";
        }
        if (this.font.width(text) <= maxW) {
            return text;
        }
        return this.font.plainSubstrByWidth(text, Math.max(4, maxW - 6)) + "...";
    }

    private static String formatCompactEnergy(int energy) {
        if (energy >= 1_000_000) {
            return String.format(Locale.ROOT, "%.1fM", energy / 1_000_000.0D);
        }
        if (energy >= 1_000) {
            return (energy / 1_000) + "k";
        }
        return String.valueOf(energy);
    }

    private static String formatDuration(int seconds) {
        if (seconds < 60) {
            return seconds + "с";
        }
        int min = seconds / 60;
        int sec = seconds % 60;
        return sec == 0 ? min + "м" : min + "м " + sec + "с";
    }

    private enum BtnStyle {
        GOLD, GREEN, RED, SLATE, TAB_ACTIVE, TAB_IDLE
    }

    private final class StyledButton extends AbstractButton {
        private final BtnStyle style;
        private final Runnable onPressAction;

        StyledButton(int x, int y, int width, int height, Component message, BtnStyle style, java.util.function.Consumer<StyledButton> onPress) {
            super(x, y, width, height, message);
            this.style = style;
            this.onPressAction = () -> onPress.accept(this);
        }

        @Override
        public void onPress() {
            this.onPressAction.run();
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            boolean hovered = this.active && this.isHoveredOrFocused();
            int topCol;
            int botCol;
            int border;
            int textCol = this.active ? COL_TEXT : COL_DIM;
            boolean shadow = true;

            switch (style) {
                case GOLD -> {
                    topCol = !this.active ? 0xFF28241C : (hovered ? 0xFFF3CA61 : 0xFFE6B747);
                    botCol = !this.active ? 0xFF201D17 : (hovered ? 0xFFD49D2C : 0xFFC58C20);
                    border = this.active ? 0xFFF2CF6F : COL_BORDER;
                    if (this.active) {
                        textCol = 0xFF1E170A;
                        shadow = false;
                    }
                }
                case GREEN -> {
                    topCol = !this.active ? 0xFF1A2920 : (hovered ? 0xFF26AD61 : 0xFF1C924F);
                    botCol = !this.active ? 0xFF15211A : (hovered ? 0xFF1A8749 : 0xFF14703C);
                    border = this.active ? 0xFF34D379 : COL_BORDER;
                }
                case RED -> {
                    topCol = !this.active ? 0xFF2B1C1E : (hovered ? 0xFFE14444 : 0xFFC93434);
                    botCol = !this.active ? 0xFF231618 : (hovered ? 0xFFB82828 : 0xFF9F2020);
                    border = this.active ? 0xFFE46060 : COL_BORDER;
                }
                case TAB_ACTIVE -> {
                    topCol = 0xFF273044;
                    botCol = 0xFF1E2535;
                    border = COL_GOLD;
                    textCol = COL_GOLD;
                }
                case TAB_IDLE -> {
                    topCol = hovered ? 0xFF22293A : 0xFF1A202D;
                    botCol = hovered ? 0xFF1A202E : 0xFF151924;
                    border = COL_BORDER;
                    textCol = hovered ? COL_TEXT : COL_MUTED;
                }
                default -> {
                    topCol = !this.active ? 0xFF1A1F2B : (hovered ? 0xFF2F374C : 0xFF242B3C);
                    botCol = !this.active ? 0xFF151923 : (hovered ? 0xFF242B3C : 0xFF1C2230);
                    border = hovered ? 0xFF4B5775 : COL_PANEL_BORDER;
                }
            }

            GuiPrimitives.fillRoundedGradient(g, getX(), getY(), width, height, 3, topCol, botCol);
            GuiPrimitives.drawRoundedOutline(g, getX(), getY(), width, height, 3, border);

            int textX = getX() + width / 2;
            int textY = getY() + (height - 8) / 2;
            if (shadow) {
                g.drawCenteredString(FactoryScreen.this.font, getMessage(), textX, textY, textCol);
            } else {
                int strW = FactoryScreen.this.font.width(getMessage());
                g.drawString(FactoryScreen.this.font, getMessage(), textX - strW / 2, textY, textCol, false);
            }
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput narration) {
            this.defaultButtonNarrationText(narration);
        }
    }
}
