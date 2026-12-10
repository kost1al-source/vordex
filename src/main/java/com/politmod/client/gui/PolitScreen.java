package com.politmod.client.gui;

import com.politmod.PolitMod;
import com.politmod.client.NationFlagCache;
import com.politmod.client.PolitHudOverlay;
import com.politmod.data.CityResource;
import com.politmod.data.FactoryKind;
import com.politmod.data.Nation;
import com.politmod.data.NationBuilding;
import com.politmod.data.NationPalette;
import com.politmod.data.NationRole;
import com.politmod.data.ResourceProducer;
import com.politmod.integration.BuyerCatalog;
import com.politmod.integration.MilitaryCatalog;
import com.politmod.network.ModNetwork;
import com.politmod.network.PolitSyncData;
import com.politmod.network.packet.*;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Main interactive GUI screen opened via /polit or the PolitMod keybind.
 */
public class PolitScreen extends Screen {
    private static final ResourceLocation CREST_ICON = ResourceLocation.tryBuild(PolitMod.MODID, "textures/gui/crest.png");
    private static final ResourceLocation ENVELOPE_ICON = ResourceLocation.tryBuild(PolitMod.MODID, "textures/gui/envelope.png");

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

    private static final int HEADER_H = 38;
    private static final int TAB_BAR_H = 26;
    private static final int TOAST_GAP = 7;
    private static final int TOAST_H = 22;

    private PolitSyncData data;
    private int activeTab = 0; // 0 = Territory, 1 = Members, 2 = Invite, 3 = Economy, 4 = Buildings
    private int activeBuildingCategory = 0; // 0 = Military, 1 = Civilian, 2 = Economy, 3 = Science
    private int scrollOffset = 0;
    private int selectedColorIndex = 0;
    private byte[] pendingFlagPng = new byte[0];

    private String savedNationName = "";
    private String savedNationTag = "";
    private String savedInviteName = "";
    private String savedTreasuryAmount = "50";
    private String savedPayTarget = "";
    private String savedPayAmount = "25";

    @Nullable private EditBox nameBox;
    @Nullable private EditBox tagBox;
    @Nullable private EditBox inviteNameBox;
    @Nullable private EditBox treasuryAmountBox;
    @Nullable private EditBox payTargetBox;
    @Nullable private EditBox payAmountBox;

    private int nameFrameX, nameFrameY, nameFrameW;
    private int tagFrameX, tagFrameY, tagFrameW;
    private int inviteFrameX, inviteFrameY, inviteFrameW;
    private int treasuryAmtFrameX, treasuryAmtFrameY, treasuryAmtFrameW;
    private int payTargetFrameX, payTargetFrameY, payTargetFrameW;
    private int payAmtFrameX, payAmtFrameY, payAmtFrameW;

    @Nullable
    private Component feedbackMessage;
    private boolean feedbackSuccess = true;
    private long feedbackExpiresAt = 0L;
    private long disbandArmedUntil = 0L;

    private int panelX;
    private int panelY;
    private int panelW;
    private int panelH;

    private int swatchStartX;
    private int swatchY;
    private static final int SWATCH_SIZE = 12;
    private static final int SWATCH_GAP = 3;

    private int mapX;
    private int mapY;
    private int mapCellSize;
    private final TerrainMapRenderer mapRenderer = new TerrainMapRenderer();
    private boolean mapDirty = true;

    public PolitScreen(PolitSyncData initialData) {
        this(initialData, 0);
    }

    public PolitScreen(PolitSyncData initialData, int initialTab) {
        super(Component.translatable("politmod.gui.title"));
        this.data = initialData;
        this.activeTab = initialData.hasNation() ? Math.max(0, Math.min(6, initialTab)) : 0;
    }

    public void applySync(PolitSyncData newData, @Nullable Component feedback, boolean success) {
        captureInputs();
        this.data = newData;
        this.mapDirty = true;
        if (feedback != null) {
            this.feedbackMessage = feedback;
            this.feedbackSuccess = success;
            this.feedbackExpiresAt = System.currentTimeMillis() + 6000L;
        }
        if (!newData.hasNation()) {
            this.activeTab = 0;
            this.disbandArmedUntil = 0L;
        }
        clampScrollOffset();
        this.rebuildWidgets();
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
    public void removed() {
        this.mapRenderer.dispose();
        super.removed();
    }

    @Override
    protected void init() {
        super.init();
        this.panelW = Math.min(468, this.width - 16);
        this.panelH = Math.min(248, this.height - 20 - TOAST_GAP - TOAST_H);
        int totalH = this.panelH + TOAST_GAP + TOAST_H;
        this.panelX = (this.width - this.panelW) / 2;
        this.panelY = Math.max(8, (this.height - totalH) / 2);

        this.nameBox = null;
        this.tagBox = null;
        this.inviteNameBox = null;
        this.treasuryAmountBox = null;
        this.payTargetBox = null;
        this.payAmountBox = null;

        // Close button
        addRenderableWidget(new PolitButton(
                panelX + panelW - 28, panelY + 9, 18, 18,
                Component.literal("✕"), ButtonStyle.RED,
                b -> this.onClose()
        ));

        // Refresh button
        addRenderableWidget(new PolitButton(
                panelX + panelW - 50, panelY + 9, 18, 18,
                Component.literal("R"), ButtonStyle.SLATE,
                b -> ModNetwork.CHANNEL.sendToServer(new C2SRequestSyncPacket(false))
        ));

        // HUD sidebar toggle button
        addRenderableWidget(new PolitButton(
                panelX + panelW - 80, panelY + 9, 26, 18,
                Component.literal("HUD"),
                PolitHudOverlay.isVisible() ? ButtonStyle.TAB_ACTIVE : ButtonStyle.SLATE,
                b -> {
                    PolitHudOverlay.toggleVisible();
                    captureInputs();
                    this.rebuildWidgets();
                }
        ));

        if (!data.hasNation()) {
            initNoNationView();
        } else {
            initNationView();
        }
    }

    private void initNoNationView() {
        int pad = 10;
        int bodyY = panelY + HEADER_H + pad;
        int bodyH = panelH - HEADER_H - pad * 2;
        int leftW = (panelW - pad * 3) * 51 / 100;
        int leftX = panelX + pad;
        int rightX = panelX + pad * 2 + leftW;
        int rightW = panelW - pad * 3 - leftW;

        int fieldX = leftX + 10;
        int fieldW = leftW - 20;

        this.nameFrameX = fieldX;
        this.nameFrameY = bodyY + 38;
        this.nameFrameW = fieldW;
        this.nameBox = createStyledEditBox(fieldX, this.nameFrameY, fieldW, 24,
                Component.translatable("politmod.gui.name_hint"), savedNationName);
        addRenderableWidget(this.nameBox);

        this.tagFrameX = fieldX;
        this.tagFrameY = bodyY + 78;
        this.tagFrameW = fieldW;
        this.tagBox = createStyledEditBox(fieldX, this.tagFrameY, fieldW, 5,
                Component.translatable("politmod.gui.tag_hint"), savedNationTag);
        addRenderableWidget(this.tagBox);

        this.swatchStartX = fieldX;
        this.swatchY = bodyY + 113;

        int flagRowY = bodyY + 143;
        addRenderableWidget(new PolitButton(
                fieldX + 28, flagRowY, 76, 16,
                Component.translatable("politmod.gui.flag_upload"),
                ButtonStyle.SLATE,
                b -> {
                    byte[] loaded = NationFlagCache.openFlagFilePicker();
                    if (loaded != null && loaded.length > 0) {
                        this.pendingFlagPng = loaded;
                        NationFlagCache.invalidatePreview();
                        this.feedbackMessage = Component.translatable("politmod.gui.flag_loaded");
                        this.feedbackSuccess = true;
                        this.feedbackExpiresAt = System.currentTimeMillis() + 4000L;
                        captureInputs();
                        this.rebuildWidgets();
                    }
                }
        ));
        if (pendingFlagPng.length > 0) {
            addRenderableWidget(new PolitButton(
                    fieldX + 107, flagRowY, 54, 16,
                    Component.translatable("politmod.gui.flag_clear"),
                    ButtonStyle.RED,
                    b -> {
                        this.pendingFlagPng = new byte[0];
                        NationFlagCache.invalidatePreview();
                        captureInputs();
                        this.rebuildWidgets();
                    }
            ));
        }

        Component createLabel = data.createCost > 0
                ? Component.translatable("politmod.gui.create_btn_cost", data.createCost)
                : Component.translatable("politmod.gui.create_btn");
        addRenderableWidget(new PolitButton(
                fieldX, bodyY + bodyH - 25, fieldW, 20,
                createLabel,
                ButtonStyle.GOLD,
                b -> {
                    captureInputs();
                    int color = NationPalette.COLORS[selectedColorIndex];
                    ModNetwork.CHANNEL.sendToServer(new C2SCreateNationPacket(savedNationName, savedNationTag, color, pendingFlagPng));
                }
        ));

        List<PolitSyncData.InviteView> invites = data.invites;
        int rowH = 34;
        int listTop = bodyY + 28;
        int listH = bodyH - 34;
        int maxRows = Math.max(1, listH / (rowH + 4));
        clampScroll(invites.size(), maxRows);

        for (int i = 0; i < maxRows && (i + scrollOffset) < invites.size(); i++) {
            PolitSyncData.InviteView inv = invites.get(i + scrollOffset);
            int rowY = listTop + i * (rowH + 4);
            int btnX = rightX + rightW - 46;

            addRenderableWidget(new PolitButton(
                    btnX, rowY + 8, 18, 18,
                    Component.literal("✓"), ButtonStyle.GREEN,
                    b -> ModNetwork.CHANNEL.sendToServer(new C2SRespondInvitePacket(inv.nationId(), true))
            ));
            addRenderableWidget(new PolitButton(
                    btnX + 21, rowY + 8, 18, 18,
                    Component.literal("✕"), ButtonStyle.RED,
                    b -> ModNetwork.CHANNEL.sendToServer(new C2SRespondInvitePacket(inv.nationId(), false))
            ));
        }
    }

    private void initNationView() {
        int tabY = panelY + HEADER_H + 5;
        int tabGap = 3;
        int tabX = panelX + 10;

        Component[] tabNames = {
                Component.translatable("politmod.gui.tab.territory"),
                Component.translatable("politmod.gui.tab.members"),
                Component.translatable("politmod.gui.tab.invite"),
                Component.translatable("politmod.gui.tab.economy"),
                Component.translatable("politmod.gui.tab.buildings"),
                Component.translatable("politmod.gui.tab.warehouse"),
                Component.translatable("politmod.gui.tab.buyer")
        };
        int tabW = (panelW - 20 - tabGap * (tabNames.length - 1)) / tabNames.length;
        for (int i = 0; i < tabNames.length; i++) {
            final int tabIdx = i;
            addRenderableWidget(new PolitButton(
                    tabX + i * (tabW + tabGap), tabY, tabW, 20,
                    tabNames[i],
                    activeTab == tabIdx ? ButtonStyle.TAB_ACTIVE : ButtonStyle.TAB_IDLE,
                    b -> switchTab(tabIdx)
            ));
        }

        int bodyY = panelY + HEADER_H + TAB_BAR_H + 6;
        int bodyH = panelH - HEADER_H - TAB_BAR_H - 15;

        if (activeTab == 0) {
            initTerritoryTab(bodyY, bodyH);
        } else if (activeTab == 1) {
            initMembersTab(bodyY, bodyH);
        } else if (activeTab == 2) {
            initInviteTab(bodyY, bodyH);
        } else if (activeTab == 3) {
            initEconomyTab(bodyY, bodyH);
        } else if (activeTab == 4) {
            initBuildingsTab(bodyY, bodyH);
        } else if (activeTab == 5) {
            initWarehouseTab(bodyY, bodyH);
        } else {
            initBuyerTab(bodyY, bodyH);
        }
    }

    private void initTerritoryTab(int bodyY, int bodyH) {
        int gridSize = PolitSyncData.GRID_SIZE;
        this.mapCellSize = Math.max(12, Math.min(16, (bodyH - 26) / gridSize));
        this.mapX = panelX + 18;
        this.mapY = bodyY + 20;

        if (this.mapDirty) {
            this.mapRenderer.rebuild(this.data);
            this.mapDirty = false;
        }

        int mapTotal = mapCellSize * gridSize;
        int infoX = mapX + mapTotal + 16;
        int infoW = panelX + panelW - 12 - infoX;

        boolean canClaim = data.nation != null && data.nation.myRole().canClaim();
        if (canClaim) {
            int btnY = bodyY + bodyH - 48;
            addRenderableWidget(new PolitButton(
                    infoX + 8, btnY - 23, infoW - 16, 20,
                    Component.translatable("politmod.gui.declare_war_btn"),
                    ButtonStyle.RED,
                    b -> {
                        String url = "https://kost1al-source.github.io/vordex/portal.html?tab=diplomacy&war=1";
                        Util.getPlatform().openUri(url);
                        if (this.minecraft != null && this.minecraft.player != null) {
                            Component link = Component.literal(url).withStyle(s -> s
                                    .withColor(ChatFormatting.GOLD)
                                    .withUnderlined(true)
                                    .withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_URL, url)));
                            this.minecraft.player.sendSystemMessage(
                                    Component.translatable("politmod.msg.war_portal_link").withStyle(ChatFormatting.RED).append(link)
                            );
                        }
                    }
            ));
            Component claimLabel = data.claimCost > 0
                    ? Component.translatable("politmod.gui.claim_here_cost", data.claimCost)
                    : Component.translatable("politmod.gui.claim_here");
            addRenderableWidget(new PolitButton(
                    infoX + 8, btnY, infoW - 16, 20,
                    claimLabel,
                    ButtonStyle.GOLD,
                    b -> ModNetwork.CHANNEL.sendToServer(new C2SChunkActionPacket(data.centerChunkX, data.centerChunkZ, true))
            ));
            addRenderableWidget(new PolitButton(
                    infoX + 8, btnY + 23, infoW - 16, 20,
                    Component.translatable("politmod.gui.unclaim_here"),
                    ButtonStyle.SLATE,
                    b -> ModNetwork.CHANNEL.sendToServer(new C2SChunkActionPacket(data.centerChunkX, data.centerChunkZ, false))
            ));
        }
    }

    private void initMembersTab(int bodyY, int bodyH) {
        if (data.nation == null) {
            return;
        }
        List<PolitSyncData.MemberView> members = data.nation.members();
        NationRole myRole = data.nation.myRole();
        UUID myId = this.minecraft != null && this.minecraft.player != null ? this.minecraft.player.getUUID() : null;

        int listX = panelX + 12;
        int listW = panelW - 24;
        int rowH = 24;
        int listH = bodyH - 28;
        int maxRows = Math.max(1, listH / (rowH + 4));
        clampScroll(members.size(), maxRows);

        for (int i = 0; i < maxRows && (i + scrollOffset) < members.size(); i++) {
            PolitSyncData.MemberView member = members.get(i + scrollOffset);
            int rowY = bodyY + 4 + i * (rowH + 4);
            boolean isSelf = myId != null && myId.equals(member.playerId());

            if (!isSelf) {
                int rightBtnX = listX + listW - 23;
                if (myRole.canKick(member.role())) {
                    addRenderableWidget(new PolitButton(
                            rightBtnX, rowY + 3, 18, 18,
                            Component.literal("✕"), ButtonStyle.RED,
                            b -> ModNetwork.CHANNEL.sendToServer(new C2SMemberActionPacket(member.playerId(), C2SMemberActionPacket.Action.KICK))
                    ));
                    rightBtnX -= 22;
                }
                if (myRole.canManageRoles() && member.role() != NationRole.LEADER) {
                    boolean isOfficer = member.role() == NationRole.OFFICER;
                    addRenderableWidget(new PolitButton(
                            rightBtnX, rowY + 3, 18, 18,
                            Component.literal(isOfficer ? "↓" : "↑"),
                            isOfficer ? ButtonStyle.SLATE : ButtonStyle.GOLD,
                            b -> ModNetwork.CHANNEL.sendToServer(new C2SMemberActionPacket(
                                    member.playerId(),
                                    isOfficer ? C2SMemberActionPacket.Action.DEMOTE : C2SMemberActionPacket.Action.PROMOTE
                            ))
                    ));
                }
            }
        }

        int bottomBtnY = bodyY + bodyH - 21;
        if (myRole == NationRole.LEADER) {
            boolean armed = System.currentTimeMillis() < disbandArmedUntil;
            addRenderableWidget(new PolitButton(
                    listX, bottomBtnY, 172, 20,
                    Component.translatable(armed ? "politmod.gui.disband_confirm" : "politmod.gui.disband_btn"),
                    ButtonStyle.RED,
                    b -> {
                        long now = System.currentTimeMillis();
                        if (now < disbandArmedUntil) {
                            disbandArmedUntil = 0L;
                            ModNetwork.CHANNEL.sendToServer(new C2SLeaveOrDisbandPacket(true));
                        } else {
                            disbandArmedUntil = now + 5000L;
                            rebuildWidgets();
                        }
                    }
            ));
        } else {
            addRenderableWidget(new PolitButton(
                    listX, bottomBtnY, 154, 20,
                    Component.translatable("politmod.gui.leave_btn"),
                    ButtonStyle.RED,
                    b -> ModNetwork.CHANNEL.sendToServer(new C2SLeaveOrDisbandPacket(false))
            ));
        }
    }

    private void initInviteTab(int bodyY, int bodyH) {
        int listX = panelX + 12;
        int listW = panelW - 24;
        boolean canInvite = data.nation != null && data.nation.myRole().canInvite();

        this.inviteFrameX = listX;
        this.inviteFrameY = bodyY + 4;
        this.inviteFrameW = listW - 96;
        this.inviteNameBox = createStyledEditBox(this.inviteFrameX, this.inviteFrameY, this.inviteFrameW, 16,
                Component.translatable("politmod.gui.invite_hint"), savedInviteName);
        this.inviteNameBox.setEditable(canInvite);
        addRenderableWidget(this.inviteNameBox);

        PolitButton inviteTypedBtn = new PolitButton(
                listX + listW - 90, bodyY + 3, 90, 20,
                Component.translatable("politmod.gui.invite_btn"),
                ButtonStyle.GOLD,
                b -> {
                    captureInputs();
                    if (!savedInviteName.isBlank()) {
                        ModNetwork.CHANNEL.sendToServer(new C2SInvitePlayerPacket(savedInviteName));
                    }
                }
        );
        inviteTypedBtn.active = canInvite;
        addRenderableWidget(inviteTypedBtn);

        if (!canInvite) {
            return;
        }

        List<PolitSyncData.OnlinePlayerView> online = data.invitablePlayers;
        int rowH = 24;
        int listTop = bodyY + 42;
        int listH = bodyH - 42;
        int maxRows = Math.max(1, listH / (rowH + 4));
        clampScroll(online.size(), maxRows);

        for (int i = 0; i < maxRows && (i + scrollOffset) < online.size(); i++) {
            PolitSyncData.OnlinePlayerView player = online.get(i + scrollOffset);
            int rowY = listTop + i * (rowH + 4);
            addRenderableWidget(new PolitButton(
                    listX + listW - 86, rowY + 3, 82, 18,
                    Component.translatable("politmod.gui.invite_btn"),
                    ButtonStyle.GREEN,
                    b -> ModNetwork.CHANNEL.sendToServer(new C2SInvitePlayerPacket(player.name()))
            ));
        }
    }

    private void initEconomyTab(int bodyY, int bodyH) {
        int pad = 10;
        int leftW = (panelW - pad * 3) / 2;
        int leftX = panelX + pad;
        int rightX = panelX + pad * 2 + leftW;
        int rightW = panelW - pad * 3 - leftW;

        // Left Card: Treasury
        int lFieldX = leftX + 10;
        int lFieldW = leftW - 20;
        this.treasuryAmtFrameX = lFieldX;
        this.treasuryAmtFrameY = bodyY + 66;
        this.treasuryAmtFrameW = lFieldW;
        this.treasuryAmountBox = createStyledEditBox(lFieldX, this.treasuryAmtFrameY, lFieldW, 12,
                Component.translatable("politmod.gui.amount_hint"), savedTreasuryAmount);
        addRenderableWidget(this.treasuryAmountBox);

        addRenderableWidget(new PolitButton(
                lFieldX, bodyY + 91, lFieldW, 20,
                Component.translatable("politmod.gui.deposit_btn"),
                ButtonStyle.GREEN,
                b -> {
                    captureInputs();
                    long amt = parsePositiveLong(savedTreasuryAmount);
                    if (amt > 0) {
                        ModNetwork.CHANNEL.sendToServer(new C2SEconomyActionPacket(C2SEconomyActionPacket.Action.DEPOSIT, amt, ""));
                    }
                }
        ));

        boolean canWithdraw = data.nation != null && data.nation.myRole().canClaim();
        PolitButton withdrawBtn = new PolitButton(
                lFieldX, bodyY + 115, lFieldW, 20,
                Component.translatable("politmod.gui.withdraw_btn"),
                ButtonStyle.SLATE,
                b -> {
                    captureInputs();
                    long amt = parsePositiveLong(savedTreasuryAmount);
                    if (amt > 0) {
                        ModNetwork.CHANNEL.sendToServer(new C2SEconomyActionPacket(C2SEconomyActionPacket.Action.WITHDRAW, amt, ""));
                    }
                }
        );
        withdrawBtn.active = canWithdraw;
        addRenderableWidget(withdrawBtn);

        // Right Card: Transfer PolitCoins
        int rFieldX = rightX + 10;
        int rFieldW = rightW - 20;
        this.payTargetFrameX = rFieldX;
        this.payTargetFrameY = bodyY + 34;
        this.payTargetFrameW = rFieldW;
        this.payTargetBox = createStyledEditBox(rFieldX, this.payTargetFrameY, rFieldW, 16,
                Component.translatable("politmod.gui.invite_hint"), savedPayTarget);
        addRenderableWidget(this.payTargetBox);

        this.payAmtFrameX = rFieldX;
        this.payAmtFrameY = bodyY + 66;
        this.payAmtFrameW = rFieldW - 64;
        this.payAmountBox = createStyledEditBox(rFieldX, this.payAmtFrameY, this.payAmtFrameW, 12,
                Component.translatable("politmod.gui.amount_hint"), savedPayAmount);
        addRenderableWidget(this.payAmountBox);

        addRenderableWidget(new PolitButton(
                rFieldX + this.payAmtFrameW + 4, bodyY + 65, 60, 20,
                Component.translatable("politmod.gui.pay_btn"),
                ButtonStyle.GOLD,
                b -> {
                    captureInputs();
                    long amt = parsePositiveLong(savedPayAmount);
                    if (amt > 0 && !savedPayTarget.isBlank()) {
                        ModNetwork.CHANNEL.sendToServer(new C2SEconomyActionPacket(C2SEconomyActionPacket.Action.PAY, amt, savedPayTarget));
                    }
                }
        ));

        List<PolitSyncData.OnlinePlayerView> online = data.allOtherOnlinePlayers;
        int listTop = bodyY + 96;
        int rowH = 19;
        int maxRows = Math.max(1, (bodyH - 100) / (rowH + 3));
        clampScroll(online.size(), maxRows);
        for (int i = 0; i < maxRows && (i + scrollOffset) < online.size(); i++) {
            PolitSyncData.OnlinePlayerView p = online.get(i + scrollOffset);
            int rowY = listTop + i * (rowH + 3);
            addRenderableWidget(new PolitButton(
                    rFieldX + rFieldW - 56, rowY + 1, 56, 17,
                    Component.translatable("politmod.gui.pick_btn"),
                    ButtonStyle.SLATE,
                    b -> {
                        this.savedPayTarget = p.name();
                        if (this.payTargetBox != null) {
                            this.payTargetBox.setValue(p.name());
                        }
                    }
            ));
        }
    }

    private void initBuildingsTab(int bodyY, int bodyH) {
        int pad = 10;
        int leftX = panelX + pad;
        int leftW = 114;
        int btnX = leftX + 8;
        int btnW = leftW - 16;
        int btnY = bodyY + 28;
        int btnH = 26;
        int gap = 6;

        BuildingCategory[] cats = BuildingCategory.values();
        for (int i = 0; i < cats.length; i++) {
            final int catIdx = i;
            BuildingCategory cat = cats[i];
            addRenderableWidget(new PolitButton(
                    btnX, btnY + i * (btnH + gap), btnW, btnH,
                    Component.translatable(cat.titleKey),
                    activeBuildingCategory == catIdx ? ButtonStyle.TAB_ACTIVE : ButtonStyle.TAB_IDLE,
                    cat.accentColor,
                    b -> {
                        this.activeBuildingCategory = catIdx;
                        this.scrollOffset = 0;
                        captureInputs();
                        this.rebuildWidgets();
                    }
            ));
        }

        if (data.nation != null) {
            int rightX = leftX + leftW + 8;
            int rightW = panelW - pad * 2 - leftW - 8;
            int rowX = rightX + 10;
            int rowW = rightW - 20;
            int rowYStart = bodyY + 38;
            int rowH = 38;
            int rowGap = 5;
            int actionBtnW = 88;
            int actionBtnX = rowX + rowW - actionBtnW - 6;
            boolean canBuild = data.nation.myRole().canClaim();

            if (activeBuildingCategory == 0) {
                FactoryKind[] factories = FactoryKind.values();
                for (int i = 0; i < factories.length; i++) {
                    FactoryKind kind = factories[i];
                    int ry = rowYStart + i * (rowH + rowGap);
                    boolean built = data.nation.hasFactory(kind);
                    if (built) {
                        addRenderableWidget(new PolitButton(
                                actionBtnX, ry + 8, actionBtnW, 22,
                                Component.translatable("politmod.gui.factory.open_btn"),
                                ButtonStyle.GREEN,
                                b -> {
                                    Minecraft mc = this.minecraft != null ? this.minecraft : Minecraft.getInstance();
                                    mc.setScreen(new FactoryScreen(this.data, kind));
                                }
                        ));
                    } else {
                        long cost = kind.getBuildCost();
                        Component label = cost > 0
                                ? Component.translatable("politmod.gui.factory.build_cost", cost)
                                : Component.translatable("politmod.gui.factory.build_btn");
                        PolitButton buildBtn = new PolitButton(
                                actionBtnX, ry + 8, actionBtnW, 22,
                                label,
                                ButtonStyle.GOLD,
                                b -> ModNetwork.CHANNEL.sendToServer(new C2SRequestPlacementPacket("factory", kind.name()))
                        );
                        buildBtn.active = canBuild;
                        addRenderableWidget(buildBtn);
                    }
                }
            } else if (activeBuildingCategory == 1 || activeBuildingCategory == 2) {
                NationBuilding.Category bCat = activeBuildingCategory == 1
                        ? NationBuilding.Category.CIVILIAN
                        : NationBuilding.Category.ECONOMY;
                NationBuilding[] buildings = NationBuilding.forCategory(bCat);
                int maxRows = 3;
                clampScroll(buildings.length, maxRows);
                int listRowW = buildings.length > maxRows ? rowW - 8 : rowW;
                int listBtnX = rowX + listRowW - actionBtnW - 6;

                for (int i = 0; i < maxRows && (i + scrollOffset) < buildings.length; i++) {
                    NationBuilding bld = buildings[i + scrollOffset];
                    int ry = rowYStart + i * (rowH + rowGap);
                    int lvl = data.nation.getBuildingLevel(bld);
                    if (lvl >= bld.getMaxLevel()) {
                        PolitButton maxBtn = new PolitButton(
                                listBtnX, ry + 8, actionBtnW, 22,
                                Component.translatable("politmod.gui.building.max_btn"),
                                ButtonStyle.SLATE,
                                b -> {
                                }
                        );
                        maxBtn.active = false;
                        addRenderableWidget(maxBtn);
                    } else {
                        long cost = bld.getCostForNextLevel(lvl);
                        Component label = lvl == 0
                                ? Component.translatable("politmod.gui.factory.build_cost", cost)
                                : Component.translatable("politmod.gui.building.upgrade_cost", cost);
                        PolitButton upBtn = new PolitButton(
                                listBtnX, ry + 8, actionBtnW, 22,
                                label,
                                lvl == 0 ? ButtonStyle.GOLD : ButtonStyle.GREEN,
                                b -> {
                                    if (lvl == 0) {
                                        ModNetwork.CHANNEL.sendToServer(new C2SRequestPlacementPacket("building", bld.name()));
                                    } else {
                                        ModNetwork.CHANNEL.sendToServer(new C2SBuildingActionPacket(bld));
                                    }
                                }
                        );
                        upBtn.active = canBuild;
                        addRenderableWidget(upBtn);
                    }
                }
            } else {
                List<IndustrySlot> slots = getIndustrySlots();
                int maxRows = 3;
                clampScroll(slots.size(), maxRows);
                int listRowW = slots.size() > maxRows ? rowW - 8 : rowW;
                int listBtnX = rowX + listRowW - actionBtnW - 6;

                for (int i = 0; i < maxRows && (i + scrollOffset) < slots.size(); i++) {
                    IndustrySlot slot = slots.get(i + scrollOffset);
                    int ry = rowYStart + i * (rowH + rowGap);
                    if (slot.isSmelter()) {
                        int sIdx = slot.smelterIndex();
                        int curLvl = data.nation.getSmelterLevel(sIdx);
                        boolean lockedByOrder = sIdx > data.nation.smelterLevels().size();
                        if (curLvl >= 3) {
                            PolitButton maxBtn = new PolitButton(
                                    listBtnX, ry + 8, actionBtnW, 22,
                                    Component.translatable("politmod.gui.building.max_btn"),
                                    ButtonStyle.SLATE, b -> {}
                            );
                            maxBtn.active = false;
                            addRenderableWidget(maxBtn);
                        } else {
                            long cost = Nation.getSmelterCoinCost(sIdx, curLvl);
                            Component label = curLvl == 0
                                    ? Component.translatable("politmod.gui.factory.build_cost", cost)
                                    : Component.translatable("politmod.gui.building.upgrade_cost", cost);
                            PolitButton upBtn = new PolitButton(
                                    listBtnX, ry + 8, actionBtnW, 22,
                                    label,
                                    curLvl == 0 ? ButtonStyle.GOLD : ButtonStyle.GREEN,
                                    b -> {
                                        if (curLvl == 0) {
                                            ModNetwork.CHANNEL.sendToServer(new C2SRequestPlacementPacket("smelter", String.valueOf(sIdx)));
                                        } else {
                                            ModNetwork.CHANNEL.sendToServer(C2SIndustryActionPacket.upgradeSmelter(sIdx));
                                        }
                                    }
                            );
                            upBtn.active = canBuild && !lockedByOrder;
                            addRenderableWidget(upBtn);
                        }
                    } else {
                        ResourceProducer prod = slot.producer();
                        int curLvl = data.nation.getProducerLevel(prod);
                        if (curLvl >= ResourceProducer.MAX_LEVEL) {
                            PolitButton maxBtn = new PolitButton(
                                    listBtnX, ry + 8, actionBtnW, 22,
                                    Component.translatable("politmod.gui.building.max_btn"),
                                    ButtonStyle.SLATE, b -> {}
                            );
                            maxBtn.active = false;
                            addRenderableWidget(maxBtn);
                        } else {
                            long cost = prod.getCoinCostForNextLevel(curLvl);
                            Component label = curLvl == 0
                                    ? Component.translatable("politmod.gui.factory.build_cost", cost)
                                    : Component.translatable("politmod.gui.building.upgrade_cost", cost);
                            PolitButton upBtn = new PolitButton(
                                    listBtnX, ry + 8, actionBtnW, 22,
                                    label,
                                    curLvl == 0 ? ButtonStyle.GOLD : ButtonStyle.GREEN,
                                    b -> {
                                        if (curLvl == 0) {
                                            ModNetwork.CHANNEL.sendToServer(new C2SRequestPlacementPacket("producer", prod.name()));
                                        } else {
                                            ModNetwork.CHANNEL.sendToServer(C2SIndustryActionPacket.upgradeProducer(prod));
                                        }
                                    }
                            );
                            upBtn.active = canBuild;
                            addRenderableWidget(upBtn);
                        }
                    }
                }
            }
        }
    }

    private void initWarehouseTab(int bodyY, int bodyH) {
        if (data.nation == null) {
            return;
        }
        addRenderableWidget(new PolitButton(
                panelX + panelW - 114, bodyY + 5, 96, 17,
                Component.translatable("politmod.gui.warehouse.deposit_all"),
                ButtonStyle.GREEN,
                b -> ModNetwork.CHANNEL.sendToServer(C2SIndustryActionPacket.depositAll())
        ));

        List<CityResource> resources = getAvailableResources();
        int rowX = panelX + 16;
        int rowW = panelW - 38;
        int rowYStart = bodyY + 33;
        int rowH = 22;
        int rowGap = 3;
        int maxRows = Math.max(1, (bodyH - 38) / (rowH + rowGap));
        clampScroll(resources.size(), maxRows);

        boolean canManage = data.nation.myRole().canClaim();
        for (int i = 0; i < maxRows && (i + scrollOffset) < resources.size(); i++) {
            CityResource res = resources.get(i + scrollOffset);
            int ry = rowYStart + i * (rowH + rowGap);
            int rightEdge = rowX + rowW;

            addRenderableWidget(new PolitButton(
                    rightEdge - 112, ry + 2, 32, 18,
                    Component.literal("+16"), ButtonStyle.GREEN,
                    b -> ModNetwork.CHANNEL.sendToServer(C2SIndustryActionPacket.depositResource(res, 16))
            ));
            addRenderableWidget(new PolitButton(
                    rightEdge - 77, ry + 2, 32, 18,
                    Component.literal("-16"), ButtonStyle.SLATE,
                    b -> ModNetwork.CHANNEL.sendToServer(C2SIndustryActionPacket.withdrawResource(res, 16))
            ));
            PolitButton sellBtn = new PolitButton(
                    rightEdge - 42, ry + 2, 42, 18,
                    Component.translatable("politmod.gui.warehouse.sell_btn"), ButtonStyle.GOLD,
                    b -> ModNetwork.CHANNEL.sendToServer(C2SIndustryActionPacket.sellResource(res, 16))
            );
            sellBtn.active = canManage && data.nation.getResourceAmount(res) > 0;
            addRenderableWidget(sellBtn);
        }
    }

    private EditBox createStyledEditBox(int frameX, int frameY, int frameW, int maxLength, Component hint, String initialValue) {
        EditBox box = new EditBox(this.font, frameX + 6, frameY + 5, frameW - 12, 10, hint);
        box.setBordered(false);
        box.setMaxLength(maxLength);
        box.setTextColor(COL_TEXT);
        box.setTextColorUneditable(COL_DIM);
        box.setHint(hint.copy().withStyle(s -> s.withColor(0xFF6B768B)));
        box.setValue(initialValue);
        return box;
    }

    private void switchTab(int tab) {
        captureInputs();
        this.activeTab = tab;
        this.scrollOffset = 0;
        this.disbandArmedUntil = 0L;
        this.rebuildWidgets();
    }

    private void captureInputs() {
        if (this.nameBox != null) this.savedNationName = this.nameBox.getValue();
        if (this.tagBox != null) this.savedNationTag = this.tagBox.getValue();
        if (this.inviteNameBox != null) this.savedInviteName = this.inviteNameBox.getValue();
        if (this.treasuryAmountBox != null) this.savedTreasuryAmount = this.treasuryAmountBox.getValue();
        if (this.payTargetBox != null) this.savedPayTarget = this.payTargetBox.getValue();
        if (this.payAmountBox != null) this.savedPayAmount = this.payAmountBox.getValue();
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

    private static long parsePositiveLong(String s) {
        try {
            return Math.max(0L, Long.parseLong(s.trim()));
        } catch (NumberFormatException e) {
            return 0L;
        }
    }

    private void initBuyerTab(int bodyY, int bodyH) {
        List<BuyerCatalog.ResolvedEntry> entries = BuyerCatalog.getAvailableEntries();
        int rowH = 26;
        int listH = bodyH - 34;
        int maxRows = Math.max(1, listH / (rowH + 3));
        clampScroll(entries.size(), maxRows);

        int cardX = panelX + 10;
        int cardW = panelW - 20;
        int listTop = bodyY + 28;
        int btnYOff = (rowH - 16) / 2;
        int rightEdge = cardX + cardW - 10;

        for (int i = 0; i < maxRows && (i + scrollOffset) < entries.size(); i++) {
            BuyerCatalog.ResolvedEntry entry = entries.get(i + scrollOffset);
            int rowY = listTop + i * (rowH + 3);
            addRenderableWidget(new PolitButton(
                    rightEdge - 96, rowY + btnYOff, 26, 16,
                    Component.literal("×1"), ButtonStyle.SLATE,
                    b -> ModNetwork.CHANNEL.sendToServer(new C2SBuyerActionPacket(entry.itemId(), 1))
            ));
            addRenderableWidget(new PolitButton(
                    rightEdge - 67, rowY + btnYOff, 30, 16,
                    Component.literal("×16"), ButtonStyle.SLATE,
                    b -> ModNetwork.CHANNEL.sendToServer(new C2SBuyerActionPacket(entry.itemId(), 16))
            ));
            addRenderableWidget(new PolitButton(
                    rightEdge - 34, rowY + btnYOff, 34, 16,
                    Component.translatable("politmod.gui.buyer.sell_all"), ButtonStyle.GOLD,
                    b -> ModNetwork.CHANNEL.sendToServer(new C2SBuyerActionPacket(entry.itemId(), -1))
            ));
        }
    }

    private void clampScrollOffset() {
        if (scrollOffset < 0) scrollOffset = 0;
    }

    private void clampScroll(int totalItems, int visibleRows) {
        int maxScroll = Math.max(0, totalItems - visibleRows);
        if (scrollOffset > maxScroll) scrollOffset = maxScroll;
        if (scrollOffset < 0) scrollOffset = 0;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(g);

        GuiPrimitives.fillRoundedRect(g, panelX - 2, panelY - 1, panelW + 4, panelH + 4, 5, 0x8806080D);
        GuiPrimitives.fillRoundedGradient(g, panelX, panelY, panelW, panelH, 4, COL_PANEL_TOP, COL_PANEL_BOT);
        GuiPrimitives.drawRoundedOutline(g, panelX, panelY, panelW, panelH, 4, COL_PANEL_BORDER);

        g.fill(panelX + 1, panelY + HEADER_H, panelX + panelW - 1, panelY + HEADER_H + 1, COL_BORDER);
        renderHeader(g);

        if (!data.hasNation()) {
            renderNoNationContent(g, mouseX, mouseY);
        } else {
            renderNationContent(g, mouseX, mouseY);
        }

        renderFloatingStatusBar(g);
        super.render(g, mouseX, mouseY, partialTick);

        if (data.hasNation() && activeTab == 0) {
            renderChunkTooltip(g, mouseX, mouseY);
        } else if (data.hasNation() && activeTab == 4) {
            renderBuildingTooltip(g, mouseX, mouseY);
        } else if (data.hasNation() && activeTab == 5) {
            renderWarehouseTooltip(g, mouseX, mouseY);
        }
    }

    private void renderHeader(GuiGraphics g) {
        if (data.hasNation() && data.nation != null) {
            int crestX = panelX + 13;
            int crestY = panelY + 10;
            ResourceLocation flagTex = NationFlagCache.getOrCreate(data.nation.id(), data.nation.flagPng());
            int textOffset;
            if (flagTex != null) {
                GuiPrimitives.fillRoundedRect(g, crestX - 1, crestY, 26, 17, 2, COL_CARD_INNER);
                g.blit(flagTex, crestX, crestY + 1, 0, 0, 24, 15, 24, 15);
                GuiPrimitives.drawRoundedOutline(g, crestX - 1, crestY, 26, 17, 2, 0xDDFFFFFF);
                textOffset = 32;
            } else {
                int color = 0xFF000000 | (data.nation.color() & 0xFFFFFF);
                GuiPrimitives.fillRoundedRect(g, crestX, crestY, 18, 18, 3, color);
                GuiPrimitives.drawRoundedOutline(g, crestX, crestY, 18, 18, 3, 0xDDFFFFFF);
                textOffset = 26;
            }

            String title = "[" + data.nation.tag() + "] " + data.nation.name();
            g.drawString(this.font, title, crestX + textOffset, panelY + 9, COL_TEXT, true);

            Component sub = Component.translatable(
                    "politmod.gui.header_stats",
                    Component.translatable(data.nation.myRole().getTranslationKey()),
                    data.nation.claimCount(),
                    data.nation.maxClaims()
            );
            g.drawString(this.font, sub, crestX + textOffset, panelY + 21, COL_MUTED, false);
        } else {
            if (CREST_ICON != null) {
                g.blit(CREST_ICON, panelX + 13, panelY + 10, 0, 0, 16, 18, 16, 18);
            }
            g.drawString(this.font, Component.translatable("politmod.gui.title"), panelX + 35, panelY + 9, COL_TEXT, true);
            g.drawString(this.font, Component.translatable("politmod.gui.subtitle_no_nation"), panelX + 35, panelY + 21, COL_MUTED, false);
        }

        // PolitCoins balance pill in header
        String coinText = data.myCoins + " PC";
        int pillW = this.font.width(coinText) + 12;
        int pillX = panelX + panelW - 86 - pillW;
        int pillY = panelY + 10;
        GuiPrimitives.fillRoundedRect(g, pillX, pillY, pillW, 16, 3, COL_CARD_INNER);
        GuiPrimitives.drawRoundedOutline(g, pillX, pillY, pillW, 16, 3, 0xFF8C6B28);
        g.drawString(this.font, coinText, pillX + 6, pillY + 4, 0xFFF2C452, false);
    }

    private void renderNoNationContent(GuiGraphics g, int mouseX, int mouseY) {
        int pad = 10;
        int bodyY = panelY + HEADER_H + pad;
        int bodyH = panelH - HEADER_H - pad * 2;
        int leftW = (panelW - pad * 3) * 51 / 100;
        int leftX = panelX + pad;
        int rightX = panelX + pad * 2 + leftW;
        int rightW = panelW - pad * 3 - leftW;

        drawCard(g, leftX, bodyY, leftW, bodyH);
        g.drawString(this.font, Component.translatable("politmod.gui.create_title"), leftX + 10, bodyY + 8, COL_GOLD, false);
        GuiPrimitives.drawGoldDivider(g, leftX + 10, bodyY + 19, leftW - 20);

        g.drawString(this.font, Component.translatable("politmod.gui.name_label"), leftX + 10, bodyY + 26, COL_MUTED, false);
        drawInputFrame(g, nameFrameX, nameFrameY, nameFrameW, nameBox != null && nameBox.isFocused());

        g.drawString(this.font, Component.translatable("politmod.gui.tag_label"), leftX + 10, bodyY + 66, COL_MUTED, false);
        drawInputFrame(g, tagFrameX, tagFrameY, tagFrameW, tagBox != null && tagBox.isFocused());

        g.drawString(this.font, Component.translatable("politmod.gui.color_label"), leftX + 10, bodyY + 101, COL_MUTED, false);
        for (int i = 0; i < NationPalette.COLORS.length; i++) {
            int col = i % 12;
            int row = i / 12;
            int sx = swatchStartX + col * (SWATCH_SIZE + SWATCH_GAP);
            int sy = swatchY + row * (SWATCH_SIZE + SWATCH_GAP);
            int argb = 0xFF000000 | NationPalette.COLORS[i];
            if (i == selectedColorIndex) {
                GuiPrimitives.fillRoundedRect(g, sx - 2, sy - 2, SWATCH_SIZE + 4, SWATCH_SIZE + 4, 3, 0xFFF8FAFC);
                GuiPrimitives.fillRoundedRect(g, sx - 1, sy - 1, SWATCH_SIZE + 2, SWATCH_SIZE + 2, 2, COL_CARD_BG);
            }
            GuiPrimitives.fillRoundedRect(g, sx, sy, SWATCH_SIZE, SWATCH_SIZE, 2, argb);
            if (i != selectedColorIndex) {
                int border = (mouseX >= sx && mouseX < sx + SWATCH_SIZE && mouseY >= sy && mouseY < sy + SWATCH_SIZE)
                        ? COL_GOLD
                        : COL_BORDER;
                GuiPrimitives.drawRoundedOutline(g, sx, sy, SWATCH_SIZE, SWATCH_SIZE, 2, border);
            }
        }

        int flagY = bodyY + 143;
        GuiPrimitives.fillRoundedRect(g, swatchStartX, flagY, 24, 16, 2, COL_CARD_INNER);
        ResourceLocation previewTex = NationFlagCache.getOrCreate("preview", pendingFlagPng);
        if (previewTex != null) {
            g.blit(previewTex, swatchStartX, flagY, 0, 0, 24, 16, 24, 16);
        } else {
            int selColor = 0xFF000000 | NationPalette.COLORS[selectedColorIndex];
            GuiPrimitives.fillRoundedRect(g, swatchStartX + 2, flagY + 2, 20, 12, 1, selColor);
        }
        GuiPrimitives.drawRoundedOutline(g, swatchStartX, flagY, 24, 16, 2, COL_BORDER);

        drawCard(g, rightX, bodyY, rightW, bodyH);
        g.drawString(this.font, Component.translatable("politmod.gui.invites_title", data.invites.size()), rightX + 10, bodyY + 8, COL_GOLD, false);
        GuiPrimitives.drawGoldDivider(g, rightX + 10, bodyY + 19, rightW - 20);

        if (data.invites.isEmpty()) {
            int centerX = rightX + rightW / 2;
            int centerY = bodyY + bodyH / 2 + 2;
            if (ENVELOPE_ICON != null) {
                g.blit(ENVELOPE_ICON, centerX - 11, centerY - 18, 0, 0, 22, 16, 22, 16);
            }
            g.drawCenteredString(this.font, Component.translatable("politmod.gui.no_invites"), centerX, centerY + 4, COL_DIM);
            return;
        }

        int rowH = 34;
        int listTop = bodyY + 28;
        int listH = bodyH - 34;
        int maxRows = Math.max(1, listH / (rowH + 4));
        for (int i = 0; i < maxRows && (i + scrollOffset) < data.invites.size(); i++) {
            PolitSyncData.InviteView inv = data.invites.get(i + scrollOffset);
            int rowY = listTop + i * (rowH + 4);
            GuiPrimitives.fillRoundedRect(g, rightX + 8, rowY, rightW - 16, rowH, 3, COL_CARD_INNER);
            GuiPrimitives.drawRoundedOutline(g, rightX + 8, rowY, rightW - 16, rowH, 3, COL_BORDER);
            g.fill(rightX + 9, rowY + 3, rightX + 12, rowY + rowH - 3, 0xFF000000 | inv.color());

            g.drawString(this.font, "[" + inv.nationTag() + "] " + inv.nationName(), rightX + 17, rowY + 6, COL_TEXT, false);
            g.drawString(this.font, Component.translatable("politmod.gui.invited_by", inv.inviterName()), rightX + 17, rowY + 19, COL_MUTED, false);
        }
    }

    private void renderNationContent(GuiGraphics g, int mouseX, int mouseY) {
        int bodyY = panelY + HEADER_H + TAB_BAR_H + 6;
        int bodyH = panelH - HEADER_H - TAB_BAR_H - 15;

        if (activeTab == 0) {
            renderTerritoryTab(g, bodyY, bodyH, mouseX, mouseY);
        } else if (activeTab == 1) {
            renderMembersTab(g, bodyY, bodyH);
        } else if (activeTab == 2) {
            renderInviteTab(g, bodyY, bodyH);
        } else if (activeTab == 3) {
            renderEconomyTab(g, bodyY, bodyH);
        } else if (activeTab == 4) {
            renderBuildingsTab(g, bodyY, bodyH);
        } else if (activeTab == 5) {
            renderWarehouseTab(g, bodyY, bodyH);
        } else {
            renderBuyerTab(g, bodyY, bodyH);
        }
    }

    private void renderTerritoryTab(GuiGraphics g, int bodyY, int bodyH, int mouseX, int mouseY) {
        int gridSize = PolitSyncData.GRID_SIZE;
        int mapTotal = mapCellSize * gridSize;

        drawCard(g, panelX + 10, bodyY, mapTotal + 16, bodyH);
        g.drawString(this.font, Component.translatable("politmod.gui.map_title"), mapX, bodyY + 6, COL_GOLD, false);
        GuiPrimitives.fillRoundedRect(g, mapX - 2, mapY - 2, mapTotal + 4, mapTotal + 4, 2, COL_CARD_INNER);
        GuiPrimitives.drawRoundedOutline(g, mapX - 2, mapY - 2, mapTotal + 4, mapTotal + 4, 2, COL_BORDER);

        mapRenderer.render(g, mapX, mapY, mapTotal, data);

        if (mouseX >= mapX && mouseX < mapX + mapTotal && mouseY >= mapY && mouseY < mapY + mapTotal) {
            int dx = (mouseX - mapX) / mapCellSize;
            int dz = (mouseY - mapY) / mapCellSize;
            int cx = mapX + dx * mapCellSize;
            int cy = mapY + dz * mapCellSize;
            g.fill(cx, cy, cx + mapCellSize, cy + mapCellSize, 0x22FFE082);
            g.renderOutline(cx, cy, mapCellSize, mapCellSize, COL_GOLD);
        }

        int infoX = mapX + mapTotal + 16;
        int infoW = panelX + panelW - 12 - infoX;
        drawCard(g, infoX, bodyY, infoW, bodyH);

        if (data.nation != null) {
            g.drawString(this.font, Component.translatable("politmod.gui.claims_label", data.nation.claimCount(), data.nation.maxClaims()), infoX + 9, bodyY + 9, COL_GOLD, false);
            GuiPrimitives.drawGoldDivider(g, infoX + 9, bodyY + 20, infoW - 18);

            int barX = infoX + 9;
            int barY = bodyY + 26;
            int barW = infoW - 18;
            GuiPrimitives.fillRoundedRect(g, barX, barY, barW, 5, 2, COL_CARD_INNER);
            float ratio = data.nation.maxClaims() <= 0 ? 0f : Math.min(1f, (float) data.nation.claimCount() / data.nation.maxClaims());
            int fillW = Math.round(barW * ratio);
            if (fillW > 0) {
                GuiPrimitives.fillRoundedRect(g, barX, barY, Math.max(4, fillW), 5, 2, 0xFF000000 | data.nation.color());
            }

            g.drawString(this.font, Component.translatable("politmod.gui.treasury_short", data.nation.treasury()), infoX + 9, bodyY + 36, 0xFF4ADE80, false);
            g.drawString(this.font, Component.translatable("politmod.gui.members_count", data.nation.members().size()), infoX + 9, bodyY + 49, COL_MUTED, false);
            g.drawString(this.font, Component.translatable("politmod.gui.current_chunk", data.centerChunkX, data.centerChunkZ), infoX + 9, bodyY + 62, COL_MUTED, false);
            g.drawString(this.font, Component.translatable("politmod.gui.map_hint"), infoX + 9, bodyY + 76, COL_DIM, false);
        }
    }

    private void renderChunkTooltip(GuiGraphics g, int mouseX, int mouseY) {
        int gridSize = PolitSyncData.GRID_SIZE;
        int mapTotal = mapCellSize * gridSize;
        if (mouseX < mapX || mouseX >= mapX + mapTotal || mouseY < mapY || mouseY >= mapY + mapTotal) {
            return;
        }
        int dx = (mouseX - mapX) / mapCellSize;
        int dz = (mouseY - mapY) / mapCellSize;
        int idx = dz * gridSize + dx;
        if (idx < 0 || idx >= data.chunkGrid.size()) {
            return;
        }
        PolitSyncData.ChunkCellView cell = data.chunkGrid.get(idx);
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("politmod.gui.tooltip.chunk", cell.chunkX(), cell.chunkZ()));
        if (cell.claimed()) {
            lines.add(Component.translatable("politmod.gui.tooltip.owner", cell.nationTag(), cell.nationName())
                    .withStyle(style -> style.withColor(cell.color())));
            if (cell.ownNation() && data.nation != null && data.nation.myRole().canClaim()) {
                lines.add(Component.translatable("politmod.gui.tooltip.right_unclaim"));
            }
        } else {
            lines.add(Component.translatable("politmod.gui.tooltip.wilderness"));
            if (data.nation != null && data.nation.myRole().canClaim()) {
                lines.add(Component.translatable("politmod.gui.tooltip.left_claim"));
            }
        }
        g.renderComponentTooltip(this.font, lines, mouseX, mouseY);
    }

    private void renderMembersTab(GuiGraphics g, int bodyY, int bodyH) {
        if (data.nation == null) {
            return;
        }
        int listX = panelX + 12;
        int listW = panelW - 24;
        int rowH = 24;
        int listH = bodyH - 28;
        int maxRows = Math.max(1, listH / (rowH + 4));
        List<PolitSyncData.MemberView> members = data.nation.members();

        for (int i = 0; i < maxRows && (i + scrollOffset) < members.size(); i++) {
            PolitSyncData.MemberView member = members.get(i + scrollOffset);
            int rowY = bodyY + 4 + i * (rowH + 4);

            GuiPrimitives.fillRoundedRect(g, listX, rowY, listW, rowH, 3, COL_CARD_BG);
            GuiPrimitives.drawRoundedOutline(g, listX, rowY, listW, rowH, 3, COL_BORDER);

            int dotColor = member.online() ? COL_SUCCESS : COL_DIM;
            GuiPrimitives.fillRoundedRect(g, listX + 9, rowY + 9, 6, 6, 2, dotColor);
            g.drawString(this.font, member.name(), listX + 21, rowY + 8, COL_TEXT, false);

            int roleColor = switch (member.role()) {
                case LEADER -> COL_GOLD;
                case OFFICER -> 0xFF60A5FA;
                case CITIZEN -> COL_MUTED;
            };
            g.drawString(this.font, Component.translatable(member.role().getTranslationKey()), listX + 165, rowY + 8, roleColor, false);
        }
    }

    private void renderInviteTab(GuiGraphics g, int bodyY, int bodyH) {
        int listX = panelX + 12;
        int listW = panelW - 24;
        boolean canInvite = data.nation != null && data.nation.myRole().canInvite();

        drawInputFrame(g, inviteFrameX, inviteFrameY, inviteFrameW, inviteNameBox != null && inviteNameBox.isFocused());

        if (!canInvite) {
            g.drawCenteredString(this.font, Component.translatable("politmod.gui.no_invite_perm"), panelX + panelW / 2, bodyY + bodyH / 2, COL_MUTED);
            return;
        }

        g.drawString(this.font, Component.translatable("politmod.gui.online_players_label"), listX, bodyY + 29, COL_MUTED, false);

        List<PolitSyncData.OnlinePlayerView> online = data.invitablePlayers;
        if (online.isEmpty()) {
            g.drawCenteredString(this.font, Component.translatable("politmod.gui.no_invitable_players"), panelX + panelW / 2, bodyY + 95, COL_DIM);
            return;
        }

        int rowH = 24;
        int listTop = bodyY + 42;
        int listH = bodyH - 42;
        int maxRows = Math.max(1, listH / (rowH + 4));
        for (int i = 0; i < maxRows && (i + scrollOffset) < online.size(); i++) {
            PolitSyncData.OnlinePlayerView player = online.get(i + scrollOffset);
            int rowY = listTop + i * (rowH + 4);
            GuiPrimitives.fillRoundedRect(g, listX, rowY, listW, rowH, 3, COL_CARD_BG);
            GuiPrimitives.drawRoundedOutline(g, listX, rowY, listW, rowH, 3, COL_BORDER);
            GuiPrimitives.fillRoundedRect(g, listX + 9, rowY + 9, 6, 6, 2, COL_SUCCESS);
            g.drawString(this.font, player.name(), listX + 21, rowY + 8, COL_TEXT, false);
        }
    }

    private void renderEconomyTab(GuiGraphics g, int bodyY, int bodyH) {
        int pad = 10;
        int leftW = (panelW - pad * 3) / 2;
        int leftX = panelX + pad;
        int rightX = panelX + pad * 2 + leftW;
        int rightW = panelW - pad * 3 - leftW;

        // Left Card: Treasury
        drawCard(g, leftX, bodyY, leftW, bodyH);
        g.drawString(this.font, Component.translatable("politmod.gui.treasury_title"), leftX + 10, bodyY + 8, COL_GOLD, false);
        GuiPrimitives.drawGoldDivider(g, leftX + 10, bodyY + 19, leftW - 20);

        long treasury = data.nation != null ? data.nation.treasury() : 0L;
        g.drawString(this.font, Component.translatable("politmod.gui.treasury_value", treasury), leftX + 10, bodyY + 27, 0xFF4ADE80, false);
        g.drawString(this.font, Component.translatable("politmod.gui.wallet_value", data.myCoins), leftX + 10, bodyY + 40, 0xFFF2C452, false);
        g.drawString(this.font, Component.translatable("politmod.gui.amount_label"), leftX + 10, bodyY + 55, COL_MUTED, false);
        drawInputFrame(g, treasuryAmtFrameX, treasuryAmtFrameY, treasuryAmtFrameW, treasuryAmountBox != null && treasuryAmountBox.isFocused());

        // Right Card: Transfer PolitCoins
        drawCard(g, rightX, bodyY, rightW, bodyH);
        g.drawString(this.font, Component.translatable("politmod.gui.transfer_title"), rightX + 10, bodyY + 8, COL_GOLD, false);
        GuiPrimitives.drawGoldDivider(g, rightX + 10, bodyY + 19, rightW - 20);

        g.drawString(this.font, Component.translatable("politmod.gui.recipient_label"), rightX + 10, bodyY + 23, COL_MUTED, false);
        drawInputFrame(g, payTargetFrameX, payTargetFrameY, payTargetFrameW, payTargetBox != null && payTargetBox.isFocused());

        g.drawString(this.font, Component.translatable("politmod.gui.amount_label"), rightX + 10, bodyY + 55, COL_MUTED, false);
        drawInputFrame(g, payAmtFrameX, payAmtFrameY, payAmtFrameW, payAmountBox != null && payAmountBox.isFocused());

        List<PolitSyncData.OnlinePlayerView> online = data.allOtherOnlinePlayers;
        int rFieldX = rightX + 10;
        int rFieldW = rightW - 20;
        int listTop = bodyY + 96;
        int rowH = 19;
        int maxRows = Math.max(1, (bodyH - 100) / (rowH + 3));
        if (online.isEmpty()) {
            g.drawCenteredString(this.font, Component.translatable("politmod.gui.no_other_players"), rightX + rightW / 2, listTop + 14, COL_DIM);
        } else {
            for (int i = 0; i < maxRows && (i + scrollOffset) < online.size(); i++) {
                PolitSyncData.OnlinePlayerView p = online.get(i + scrollOffset);
                int rowY = listTop + i * (rowH + 3);
                GuiPrimitives.fillRoundedRect(g, rFieldX, rowY, rFieldW - 60, rowH, 2, COL_CARD_INNER);
                GuiPrimitives.drawRoundedOutline(g, rFieldX, rowY, rFieldW - 60, rowH, 2, COL_BORDER);
                g.drawString(this.font, p.name(), rFieldX + 6, rowY + 6, COL_TEXT, false);
            }
        }
    }

    private void renderBuildingsTab(GuiGraphics g, int bodyY, int bodyH) {
        int pad = 10;
        int leftX = panelX + pad;
        int leftW = 114;
        int rightX = leftX + leftW + 8;
        int rightW = panelW - pad * 2 - leftW - 8;

        // Left Card: Category list
        drawCard(g, leftX, bodyY, leftW, bodyH);
        g.drawString(this.font, Component.translatable("politmod.gui.buildings.categories"), leftX + 10, bodyY + 8, COL_GOLD, false);
        GuiPrimitives.drawGoldDivider(g, leftX + 10, bodyY + 19, leftW - 20);

        // Right Card: Selected category showcase
        drawCard(g, rightX, bodyY, rightW, bodyH);

        BuildingCategory[] cats = BuildingCategory.values();
        int idx = Math.max(0, Math.min(cats.length - 1, activeBuildingCategory));
        BuildingCategory cat = cats[idx];

        // Header with colored emblem + title + count badge
        GuiPrimitives.fillRoundedRect(g, rightX + 10, bodyY + 8, 8, 8, 2, cat.accentColor);
        g.drawString(this.font, Component.translatable(cat.titleKey), rightX + 23, bodyY + 8, COL_GOLD, false);

        Component countBadge;
        if (activeBuildingCategory == 0) {
            int builtCount = data.nation != null ? data.nation.builtFactories().size() : 0;
            countBadge = Component.literal(builtCount + " / " + FactoryKind.values().length);
        } else if (activeBuildingCategory == 1 || activeBuildingCategory == 2) {
            NationBuilding.Category bCat = activeBuildingCategory == 1
                    ? NationBuilding.Category.CIVILIAN
                    : NationBuilding.Category.ECONOMY;
            NationBuilding[] list = NationBuilding.forCategory(bCat);
            int totalLvl = 0;
            int maxTotal = list.length * 3;
            if (data.nation != null) {
                for (NationBuilding b : list) {
                    totalLvl += data.nation.getBuildingLevel(b);
                }
            }
            countBadge = Component.translatable("politmod.gui.building.badge_levels", totalLvl, maxTotal);
        } else {
            int builtProds = 0;
            List<IndustrySlot> slots = getIndustrySlots();
            if (data.nation != null) {
                for (IndustrySlot s : slots) {
                    if (s.isSmelter()) {
                        if (data.nation.getSmelterLevel(s.smelterIndex()) > 0) builtProds++;
                    } else if (data.nation.getProducerLevel(s.producer()) > 0) {
                        builtProds++;
                    }
                }
            }
            countBadge = Component.literal(builtProds + " / " + slots.size());
        }
        int badgeW = this.font.width(countBadge) + 10;
        int badgeX = rightX + rightW - 10 - badgeW;
        GuiPrimitives.fillRoundedRect(g, badgeX, bodyY + 5, badgeW, 13, 2, COL_CARD_INNER);
        GuiPrimitives.drawRoundedOutline(g, badgeX, bodyY + 5, badgeW, 13, 2, COL_BORDER);
        g.drawString(this.font, countBadge, badgeX + 5, bodyY + 8, COL_DIM, false);

        GuiPrimitives.drawGoldDivider(g, rightX + 10, bodyY + 19, rightW - 20);

        String subText;
        int subColor = COL_MUTED;
        if (activeBuildingCategory == 2 && data.nation != null) {
            subText = Component.translatable(
                    "politmod.gui.building.eco_income_line",
                    data.nation.economyIncomePerCycle(),
                    data.nation.economyIntervalSeconds()
            ).getString();
            if (data.nation.economyIncomePerCycle() > 0) {
                subColor = 0xFF4ADE80;
            }
        } else if (activeBuildingCategory == 3 && data.nation != null) {
            subText = Component.translatable(
                    "politmod.gui.industry.subtitle_live",
                    formatSeconds(data.nation.dayCycleRemainingSeconds()),
                    data.nation.getSmeltingPerMinute()
            ).getString();
            subColor = 0xFF38BDF8;
        } else {
            subText = Component.translatable(cat.descKey).getString();
        }
        g.drawString(this.font, trimToWidth(subText, rightW - 20), rightX + 10, bodyY + 25, subColor, false);

        int rowX = rightX + 10;
        int rowW = rightW - 20;
        int rowYStart = bodyY + 38;
        int rowH = 38;
        int rowGap = 5;
        int actionBtnW = 88;

        if (activeBuildingCategory == 0) {
            int maxTextW = rowW - actionBtnW - 22;
            FactoryKind[] factories = FactoryKind.values();
            for (int i = 0; i < factories.length; i++) {
                FactoryKind kind = factories[i];
                int ry = rowYStart + i * (rowH + rowGap);
                boolean built = data.nation != null && data.nation.hasFactory(kind);

                GuiPrimitives.fillRoundedRect(g, rowX, ry, rowW, rowH, 3, COL_CARD_INNER);
                GuiPrimitives.drawRoundedOutline(g, rowX, ry, rowW, rowH, 3, built ? 0xFF3E4B68 : COL_BORDER);
                g.fill(rowX + 2, ry + 5, rowX + 5, ry + rowH - 5, kind.getAccentColor());

                String titleText = trimToWidth(Component.translatable(kind.getTranslationKey()).getString(), maxTextW);
                g.drawString(this.font, titleText, rowX + 10, ry + 7, COL_TEXT, false);

                if (built && data.nation != null) {
                    int qCount = data.nation.ordersFor(kind).size();
                    int sCount = data.nation.storageFor(kind).size();
                    int catCount = MilitaryCatalog.getEntries(kind).size();
                    String statusStr = trimToWidth(
                            Component.translatable("politmod.gui.factory.status_built", catCount, qCount, sCount).getString(),
                            maxTextW
                    );
                    g.drawString(
                            this.font,
                            statusStr,
                            rowX + 10,
                            ry + 21,
                            qCount > 0 ? COL_GOLD : (sCount > 0 ? COL_SUCCESS : COL_MUTED),
                            false
                    );
                } else {
                    String descStr = trimToWidth(Component.translatable(kind.getDescKey()).getString(), maxTextW);
                    g.drawString(this.font, descStr, rowX + 10, ry + 21, COL_DIM, false);
                }
            }
            return;
        }

        if (activeBuildingCategory == 1 || activeBuildingCategory == 2) {
            NationBuilding.Category bCat = activeBuildingCategory == 1
                    ? NationBuilding.Category.CIVILIAN
                    : NationBuilding.Category.ECONOMY;
            NationBuilding[] buildings = NationBuilding.forCategory(bCat);
            int maxRows = 3;
            int listRowW = buildings.length > maxRows ? rowW - 8 : rowW;
            int maxTextW = listRowW - actionBtnW - 22;

            for (int i = 0; i < maxRows && (i + scrollOffset) < buildings.length; i++) {
                NationBuilding bld = buildings[i + scrollOffset];
                int ry = rowYStart + i * (rowH + rowGap);
                int lvl = data.nation != null ? data.nation.getBuildingLevel(bld) : 0;

                GuiPrimitives.fillRoundedRect(g, rowX, ry, listRowW, rowH, 3, COL_CARD_INNER);
                GuiPrimitives.drawRoundedOutline(g, rowX, ry, listRowW, rowH, 3, lvl > 0 ? 0xFF3E4B68 : COL_BORDER);
                g.fill(rowX + 2, ry + 5, rowX + 5, ry + rowH - 5, bld.getAccentColor());

                String lvlBadge = " [" + lvl + "/" + bld.getMaxLevel() + "]";
                int lvlW = this.font.width(lvlBadge);
                String nameTrim = trimToWidth(Component.translatable(bld.getTitleKey()).getString(), Math.max(20, maxTextW - lvlW));
                g.drawString(this.font, nameTrim, rowX + 10, ry + 7, COL_TEXT, false);
                g.drawString(this.font, lvlBadge, rowX + 10 + this.font.width(nameTrim), ry + 7, lvl > 0 ? COL_GOLD : COL_DIM, false);

                String effectStr = lvl > 0 ? getBuildingEffectSummary(bld, lvl) : Component.translatable(bld.getDescKey()).getString();
                g.drawString(
                        this.font,
                        trimToWidth(effectStr, maxTextW),
                        rowX + 10,
                        ry + 21,
                        lvl > 0 ? 0xFF4ADE80 : COL_DIM,
                        false
                );
            }
            if (buildings.length > maxRows) {
                drawSlimScrollbar(g, rowX + rowW - 4, rowYStart, maxRows * rowH + (maxRows - 1) * rowGap, buildings.length, maxRows, scrollOffset);
            }
            return;
        }

        // Category 3: Mines & Smelters ("Заводы")
        List<IndustrySlot> slots = getIndustrySlots();
        int maxRows = 3;
        int listRowW = slots.size() > maxRows ? rowW - 8 : rowW;
        int maxTextW = listRowW - actionBtnW - 38;

        for (int i = 0; i < maxRows && (i + scrollOffset) < slots.size(); i++) {
            IndustrySlot slot = slots.get(i + scrollOffset);
            int ry = rowYStart + i * (rowH + rowGap);

            if (slot.isSmelter()) {
                int sIdx = slot.smelterIndex();
                int lvl = data.nation != null ? data.nation.getSmelterLevel(sIdx) : 0;
                GuiPrimitives.fillRoundedRect(g, rowX, ry, listRowW, rowH, 3, COL_CARD_INNER);
                GuiPrimitives.drawRoundedOutline(g, rowX, ry, listRowW, rowH, 3, lvl > 0 ? 0xFF4B5C78 : COL_BORDER);
                g.fill(rowX + 2, ry + 5, rowX + 5, ry + rowH - 5, 0xFFF97316);
                g.renderItem(new ItemStack(Items.BLAST_FURNACE), rowX + 8, ry + 11);

                String lvlBadge = " [" + lvl + "/3]";
                int lvlW = this.font.width(lvlBadge);
                String title = Component.translatable("politmod.gui.industry.smelter_name", sIdx + 1).getString();
                String nameTrim = trimToWidth(title, Math.max(20, maxTextW - lvlW));
                g.drawString(this.font, nameTrim, rowX + 27, ry + 7, COL_TEXT, false);
                g.drawString(this.font, lvlBadge, rowX + 27 + this.font.width(nameTrim), ry + 7, lvl > 0 ? COL_GOLD : COL_DIM, false);

                String desc;
                if (lvl > 0) {
                    int perMin = (lvl == 1 ? 2 : (lvl == 2 ? 5 : 10)) * 15;
                    desc = Component.translatable("politmod.gui.industry.smelter_active", perMin).getString();
                } else {
                    desc = Component.translatable("politmod.gui.industry.smelter_desc").getString();
                }
                g.drawString(this.font, trimToWidth(desc, maxTextW), rowX + 27, ry + 21, lvl > 0 ? 0xFF4ADE80 : COL_DIM, false);
            } else {
                ResourceProducer prod = slot.producer();
                int lvl = data.nation != null ? data.nation.getProducerLevel(prod) : 0;
                GuiPrimitives.fillRoundedRect(g, rowX, ry, listRowW, rowH, 3, COL_CARD_INNER);
                GuiPrimitives.drawRoundedOutline(g, rowX, ry, listRowW, rowH, 3, lvl > 0 ? 0xFF3E4B68 : COL_BORDER);
                g.fill(rowX + 2, ry + 5, rowX + 5, ry + rowH - 5, prod.getAccentColor());
                g.renderItem(new ItemStack(prod.getOutput().getItem()), rowX + 8, ry + 11);

                String lvlBadge = " [" + lvl + "/" + ResourceProducer.MAX_LEVEL + "]";
                int lvlW = this.font.width(lvlBadge);
                String nameTrim = trimToWidth(Component.translatable(prod.getTitleKey()).getString(), Math.max(20, maxTextW - lvlW));
                g.drawString(this.font, nameTrim, rowX + 27, ry + 7, COL_TEXT, false);
                g.drawString(this.font, lvlBadge, rowX + 27 + this.font.width(nameTrim), ry + 7, lvl > 0 ? COL_GOLD : COL_DIM, false);

                String sub;
                if (lvl > 0) {
                    sub = Component.translatable("politmod.gui.industry.prod_rate", prod.getDailyAmount(lvl)).getString();
                } else {
                    sub = Component.translatable("politmod.gui.industry.prod_idle", prod.getOutput().getDisplayName().getString(), prod.getDailyAmount(1)).getString();
                }
                g.drawString(this.font, trimToWidth(sub, maxTextW), rowX + 27, ry + 21, lvl > 0 ? 0xFF4ADE80 : COL_DIM, false);
            }
        }
        if (slots.size() > maxRows) {
            drawSlimScrollbar(g, rowX + rowW - 4, rowYStart, maxRows * rowH + (maxRows - 1) * rowGap, slots.size(), maxRows, scrollOffset);
        }
    }

    private void renderWarehouseTab(GuiGraphics g, int bodyY, int bodyH) {
        drawCard(g, panelX + 10, bodyY, panelW - 20, bodyH);
        g.drawString(this.font, Component.translatable("politmod.gui.warehouse.title"), panelX + 18, bodyY + 8, COL_GOLD, false);
        if (data.nation != null) {
            Component info = Component.translatable(
                    "politmod.gui.industry.subtitle_live",
                    formatSeconds(data.nation.dayCycleRemainingSeconds()),
                    data.nation.getSmeltingPerMinute()
            );
            g.drawString(this.font, trimToWidth(info.getString(), panelW - 220), panelX + 108, bodyY + 8, 0xFF38BDF8, false);
        }
        GuiPrimitives.drawGoldDivider(g, panelX + 18, bodyY + 25, panelW - 36);

        if (data.nation == null) {
            return;
        }
        List<CityResource> resources = getAvailableResources();
        int rowX = panelX + 16;
        int rowW = panelW - 38;
        int rowYStart = bodyY + 33;
        int rowH = 22;
        int rowGap = 3;
        int maxRows = Math.max(1, (bodyH - 38) / (rowH + rowGap));

        for (int i = 0; i < maxRows && (i + scrollOffset) < resources.size(); i++) {
            CityResource res = resources.get(i + scrollOffset);
            int ry = rowYStart + i * (rowH + rowGap);
            int stored = data.nation.getResourceAmount(res);

            GuiPrimitives.fillRoundedRect(g, rowX, ry, rowW - 116, rowH, 2, COL_CARD_INNER);
            GuiPrimitives.drawRoundedOutline(g, rowX, ry, rowW - 116, rowH, 2, stored > 0 ? 0xFF3A4763 : COL_BORDER);
            g.renderItem(new ItemStack(res.getItem()), rowX + 4, ry + 3);

            String countTxt = "x" + stored;
            int cW = this.font.width(countTxt);
            int nameMaxW = rowW - 116 - 30 - cW;
            String label = res.getDisplayName().getString();
            if (res.isRawOre() && data.nation.getSmeltingPerMinute() > 0) {
                label += " →";
            }
            g.drawString(this.font, trimToWidth(label, nameMaxW), rowX + 24, ry + 7, stored > 0 ? COL_TEXT : COL_MUTED, false);
            g.drawString(this.font, countTxt, rowX + rowW - 122 - cW, ry + 7, stored > 0 ? 0xFF4ADE80 : COL_DIM, false);
        }

        if (resources.size() > maxRows) {
            drawSlimScrollbar(g, panelX + panelW - 16, rowYStart, maxRows * rowH + (maxRows - 1) * rowGap, resources.size(), maxRows, scrollOffset);
        }
    }

    private String getBuildingEffectSummary(NationBuilding bld, int lvl) {
        if (lvl <= 0) {
            return Component.translatable(bld.getDescKey()).getString();
        }
        return switch (bld) {
            case TOWN_HALL -> {
                int chunks = lvl == 1 ? 10 : (lvl == 2 ? 20 : 35);
                int disc = lvl == 1 ? 15 : (lvl == 2 ? 30 : 50);
                yield Component.translatable("politmod.gui.building.effect.town_hall", chunks, disc).getString();
            }
            case HOUSING -> {
                int perMem = lvl == 1 ? 2 : (lvl == 2 ? 4 : 7);
                yield Component.translatable("politmod.gui.building.effect.housing", perMem).getString();
            }
            case DEFENSE_HQ -> {
                int spd = lvl == 1 ? 15 : (lvl == 2 ? 30 : 50);
                String key = lvl >= 2 ? "politmod.gui.building.effect.defense_hq_speed" : "politmod.gui.building.effect.defense_hq";
                yield Component.translatable(key, spd).getString();
            }
            case TAX_OFFICE -> {
                long base = lvl == 1 ? 15 : (lvl == 2 ? 35 : 65);
                yield Component.translatable("politmod.gui.building.effect.tax_office", base, lvl).getString();
            }
            case TRADE_EXCHANGE -> {
                int disc = lvl == 1 ? 8 : (lvl == 2 ? 16 : 25);
                long perOn = lvl == 1 ? 10 : (lvl == 2 ? 22 : 40);
                yield Component.translatable("politmod.gui.building.effect.trade_exchange", disc, perOn).getString();
            }
            case STATE_BANK -> {
                long cap = lvl == 1 ? 100 : (lvl == 2 ? 250 : 500);
                yield Component.translatable("politmod.gui.building.effect.state_bank", lvl, cap).getString();
            }
            case MINT -> {
                long amt = lvl == 1 ? 35 : (lvl == 2 ? 80 : 150);
                yield Component.translatable("politmod.gui.building.effect.mint", amt).getString();
            }
            case EXPORT_HUB -> {
                long amt = lvl == 1 ? 25 : (lvl == 2 ? 55 : 100);
                int bonus = lvl == 1 ? 25 : (lvl == 2 ? 50 : 80);
                yield Component.translatable("politmod.gui.building.effect.export_hub", amt, bonus).getString();
            }
        };
    }

    private void renderBuyerTab(GuiGraphics g, int bodyY, int bodyH) {
        int cardX = panelX + 10;
        int cardW = panelW - 20;
        drawCard(g, cardX, bodyY, cardW, bodyH);

        g.drawString(this.font, Component.translatable("politmod.gui.buyer.title"), cardX + 10, bodyY + 8, COL_GOLD, false);
        Component bonusHint = Component.translatable("politmod.gui.buyer.bonus_hint");
        g.drawString(this.font, bonusHint, cardX + cardW - 10 - this.font.width(bonusHint), bodyY + 8, 0xFF2DD4BF, false);
        GuiPrimitives.drawGoldDivider(g, cardX + 10, bodyY + 19, cardW - 20);

        List<BuyerCatalog.ResolvedEntry> entries = BuyerCatalog.getAvailableEntries();
        int rowH = 26;
        int listTop = bodyY + 28;
        int listH = bodyH - 34;
        int maxRows = Math.max(1, listH / (rowH + 3));

        var player = Minecraft.getInstance().player;
        for (int i = 0; i < maxRows && (i + scrollOffset) < entries.size(); i++) {
            int idx = i + scrollOffset;
            BuyerCatalog.ResolvedEntry entry = entries.get(idx);
            boolean isBonus = idx == data.buyerBonusIndex;
            int unitPrice = BuyerCatalog.computeUnitPrice(entry.basePrice(), isBonus);

            int rowX = cardX + 10;
            int rowY = listTop + i * (rowH + 3);
            int rowW = cardW - 20;

            GuiPrimitives.fillRoundedRect(g, rowX, rowY, rowW, rowH, 3, COL_CARD_INNER);
            GuiPrimitives.drawRoundedOutline(g, rowX, rowY, rowW, rowH, 3, isBonus ? 0xFFE5B84B : COL_BORDER);

            g.renderItem(new ItemStack(entry.item()), rowX + 5, rowY + 5);

            String itemName = trimToWidth(entry.item().getDescription().getString(), rowW - 205);
            g.drawString(this.font, itemName, rowX + 26, rowY + 4, COL_TEXT, false);

            int owned = 0;
            if (player != null) {
                var inv = player.getInventory();
                for (int s = 0; s < inv.getContainerSize(); s++) {
                    ItemStack st = inv.getItem(s);
                    if (!st.isEmpty() && st.getItem() == entry.item()) {
                        owned += st.getCount();
                    }
                }
            }
            Component sub = Component.translatable("politmod.gui.buyer.owned", owned);
            g.drawString(this.font, sub, rowX + 26, rowY + 14, owned > 0 ? COL_MUTED : COL_DIM, false);

            String priceStr = unitPrice + " PC";
            int priceX = rowX + rowW - 148;
            g.drawString(this.font, priceStr, priceX, rowY + 9, COL_GOLD, false);
            if (isBonus) {
                int bx = priceX + this.font.width(priceStr) + 4;
                GuiPrimitives.fillRoundedRect(g, bx, rowY + 7, 24, 12, 2, 0xFF1F4E3D);
                g.drawString(this.font, "×1.5", bx + 2, rowY + 9, 0xFF4ADE80, false);
            }
        }

        if (entries.size() > maxRows) {
            String pageStr = (scrollOffset + 1) + "-" + Math.min(entries.size(), scrollOffset + maxRows) + " / " + entries.size();
            g.drawString(this.font, pageStr, cardX + 10, bodyY + bodyH - 11, COL_DIM, false);
        }
    }

    private void renderBuildingTooltip(GuiGraphics g, int mouseX, int mouseY) {
        if (data.nation == null) {
            return;
        }
        int bodyY = panelY + HEADER_H + TAB_BAR_H + 6;
        int pad = 10;
        int leftW = 114;
        int rightX = panelX + pad + leftW + 8;
        int rightW = panelW - pad * 2 - leftW - 8;
        int rowX = rightX + 10;
        int rowW = rightW - 20;
        int rowYStart = bodyY + 38;
        int rowH = 38;
        int rowGap = 5;

        if (activeBuildingCategory == 0) {
            FactoryKind[] factories = FactoryKind.values();
            for (int i = 0; i < factories.length; i++) {
                int ry = rowYStart + i * (rowH + rowGap);
                if (mouseX >= rowX && mouseX < rowX + rowW - 94 && mouseY >= ry && mouseY < ry + rowH) {
                    FactoryKind fk = factories[i];
                    List<Component> lines = new ArrayList<>();
                    lines.add(Component.translatable(fk.getTranslationKey()).withStyle(s -> s.withColor(fk.getAccentColor())));
                    lines.add(Component.translatable(fk.getDescKey()).withStyle(s -> s.withColor(COL_MUTED)));
                    if (!data.nation.hasFactory(fk)) {
                        appendCostChecklist(lines, fk.getBuildCost(), fk.getResourceCost());
                    }
                    g.renderComponentTooltip(this.font, lines, mouseX, mouseY);
                    return;
                }
            }
            return;
        }

        if (activeBuildingCategory == 1 || activeBuildingCategory == 2) {
            NationBuilding.Category bCat = activeBuildingCategory == 1
                    ? NationBuilding.Category.CIVILIAN
                    : NationBuilding.Category.ECONOMY;
            NationBuilding[] buildings = NationBuilding.forCategory(bCat);
            int maxRows = 3;
            for (int i = 0; i < maxRows && (i + scrollOffset) < buildings.length; i++) {
                int ry = rowYStart + i * (rowH + rowGap);
                if (mouseX >= rowX && mouseX < rowX + rowW - 94 && mouseY >= ry && mouseY < ry + rowH) {
                    NationBuilding bld = buildings[i + scrollOffset];
                    int lvl = data.nation.getBuildingLevel(bld);
                    List<Component> lines = new ArrayList<>();
                    lines.add(Component.translatable(bld.getTitleKey()).withStyle(s -> s.withColor(bld.getAccentColor())));
                    lines.add(Component.translatable("politmod.gui.building.tooltip.level", lvl, bld.getMaxLevel())
                            .withStyle(s -> s.withColor(COL_GOLD)));
                    if (lvl > 0) {
                        lines.add(Component.literal("✔ " + getBuildingEffectSummary(bld, lvl))
                                .withStyle(s -> s.withColor(0xFF4ADE80)));
                    } else {
                        lines.add(Component.translatable(bld.getDescKey()).withStyle(s -> s.withColor(COL_MUTED)));
                    }
                    if (lvl < bld.getMaxLevel()) {
                        lines.add(Component.translatable("politmod.gui.building.tooltip.next", getBuildingEffectSummary(bld, lvl + 1))
                                .withStyle(s -> s.withColor(COL_MUTED)));
                        appendCostChecklist(lines, bld.getCostForNextLevel(lvl), bld.getResourceCostForNextLevel(lvl));
                    }
                    g.renderComponentTooltip(this.font, lines, mouseX, mouseY);
                    return;
                }
            }
            return;
        }

        List<IndustrySlot> slots = getIndustrySlots();
        int maxRows = 3;
        for (int i = 0; i < maxRows && (i + scrollOffset) < slots.size(); i++) {
            int ry = rowYStart + i * (rowH + rowGap);
            if (mouseX >= rowX && mouseX < rowX + rowW - 94 && mouseY >= ry && mouseY < ry + rowH) {
                IndustrySlot slot = slots.get(i + scrollOffset);
                List<Component> lines = new ArrayList<>();
                if (slot.isSmelter()) {
                    int sIdx = slot.smelterIndex();
                    int lvl = data.nation.getSmelterLevel(sIdx);
                    lines.add(Component.translatable("politmod.gui.industry.smelter_name", sIdx + 1).withStyle(s -> s.withColor(0xFFF97316)));
                    lines.add(Component.translatable("politmod.gui.building.tooltip.level", lvl, 3).withStyle(s -> s.withColor(COL_GOLD)));
                    lines.add(Component.translatable("politmod.gui.industry.smelter_tip").withStyle(s -> s.withColor(COL_MUTED)));
                    if (lvl < 3) {
                        int nextRate = (lvl == 0 ? 2 : (lvl == 1 ? 5 : 10)) * 15;
                        lines.add(Component.translatable("politmod.gui.building.tooltip.next", nextRate + "/мин").withStyle(s -> s.withColor(0xFF4ADE80)));
                        appendCostChecklist(lines, Nation.getSmelterCoinCost(sIdx, lvl), Nation.getSmelterResourceCost(sIdx, lvl));
                    }
                } else {
                    ResourceProducer p = slot.producer();
                    int lvl = data.nation.getProducerLevel(p);
                    lines.add(Component.translatable(p.getTitleKey()).withStyle(s -> s.withColor(p.getAccentColor())));
                    lines.add(Component.translatable("politmod.gui.building.tooltip.level", lvl, ResourceProducer.MAX_LEVEL)
                            .withStyle(s -> s.withColor(COL_GOLD)));
                    if (lvl > 0) {
                        lines.add(Component.translatable("politmod.gui.industry.prod_rate", p.getDailyAmount(lvl))
                                .withStyle(s -> s.withColor(0xFF4ADE80)));
                    }
                    if (lvl < ResourceProducer.MAX_LEVEL) {
                        lines.add(Component.translatable("politmod.gui.building.tooltip.next",
                                Component.translatable("politmod.gui.industry.prod_rate", p.getDailyAmount(lvl + 1)).getString())
                                .withStyle(s -> s.withColor(COL_MUTED)));
                        appendCostChecklist(lines, p.getCoinCostForNextLevel(lvl), p.getResourceCostForNextLevel(lvl));
                    }
                }
                g.renderComponentTooltip(this.font, lines, mouseX, mouseY);
                return;
            }
        }
    }

    private void renderWarehouseTooltip(GuiGraphics g, int mouseX, int mouseY) {
        if (data.nation == null) {
            return;
        }
        int bodyY = panelY + HEADER_H + TAB_BAR_H + 6;
        int bodyH = panelH - HEADER_H - TAB_BAR_H - 15;
        List<CityResource> resources = getAvailableResources();
        int rowX = panelX + 16;
        int rowW = panelW - 38;
        int rowYStart = bodyY + 33;
        int rowH = 22;
        int rowGap = 3;
        int maxRows = Math.max(1, (bodyH - 38) / (rowH + rowGap));

        for (int i = 0; i < maxRows && (i + scrollOffset) < resources.size(); i++) {
            int ry = rowYStart + i * (rowH + rowGap);
            if (mouseX >= rowX && mouseX < rowX + rowW - 116 && mouseY >= ry && mouseY < ry + rowH) {
                CityResource r = resources.get(i + scrollOffset);
                List<Component> lines = new ArrayList<>();
                lines.add(r.getDisplayName().copy().withStyle(s -> s.withColor(r.getColor())));
                lines.add(Component.translatable("politmod.gui.warehouse.tip_stored", data.nation.getResourceAmount(r))
                        .withStyle(s -> s.withColor(0xFF4ADE80)));
                lines.add(Component.translatable("politmod.gui.warehouse.tip_inv", countClientInv(r))
                        .withStyle(s -> s.withColor(COL_MUTED)));
                long sell16 = Math.max(1L, Math.round(16 * r.getSellPriceEach() * data.nation.sellBonusMul()));
                lines.add(Component.translatable("politmod.gui.warehouse.tip_sell", sell16)
                        .withStyle(s -> s.withColor(COL_GOLD)));
                if (r.isRawOre() && r.getSmeltsInto() != null) {
                    lines.add(Component.translatable("politmod.gui.warehouse.tip_smelts", r.getSmeltsInto().getDisplayName())
                            .withStyle(s -> s.withColor(0xFF38BDF8)));
                }
                g.renderComponentTooltip(this.font, lines, mouseX, mouseY);
                return;
            }
        }
    }

    private void appendCostChecklist(List<Component> lines, long coins, Map<CityResource, Integer> resCost) {
        boolean hasCoins = data.nation.treasury() >= coins || data.myCoins >= coins;
        lines.add(Component.literal("PC: " + coins)
                .withStyle(s -> s.withColor(hasCoins ? 0xFF4ADE80 : 0xFFEF4444)));
        for (Map.Entry<CityResource, Integer> e : resCost.entrySet()) {
            CityResource r = e.getKey();
            int need = e.getValue();
            int have = data.nation.getResourceAmount(r) + countClientInv(r);
            lines.add(Component.literal(r.getDisplayName().getString() + ": " + need + " (" + have + ")")
                    .withStyle(s -> s.withColor(have >= need ? 0xFF4ADE80 : 0xFFEF4444)));
        }
    }

    private int countClientInv(CityResource r) {
        if (this.minecraft == null || this.minecraft.player == null) {
            return 0;
        }
        Item item = r.getItem();
        if (item == Items.AIR) {
            return 0;
        }
        int total = 0;
        var inv = this.minecraft.player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack st = inv.getItem(i);
            if (!st.isEmpty() && st.is(item)) {
                total += st.getCount();
            }
        }
        return total;
    }

    private void drawSlimScrollbar(GuiGraphics g, int x, int y, int h, int total, int visible, int offset) {
        GuiPrimitives.fillRoundedRect(g, x, y, 3, h, 1, COL_CARD_INNER);
        int maxOff = Math.max(1, total - visible);
        int thumbH = Math.max(14, (h * visible) / Math.max(1, total));
        int thumbY = y + Math.round(((float) offset / maxOff) * (h - thumbH));
        GuiPrimitives.fillRoundedRect(g, x, thumbY, 3, thumbH, 1, COL_GOLD);
    }

    private record IndustrySlot(int smelterIndex, @Nullable ResourceProducer producer) {
        boolean isSmelter() {
            return smelterIndex >= 0;
        }
    }

    private static List<IndustrySlot> getIndustrySlots() {
        List<IndustrySlot> list = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            list.add(new IndustrySlot(i, null));
        }
        for (ResourceProducer p : ResourceProducer.values()) {
            if (p.isAvailable()) {
                list.add(new IndustrySlot(-1, p));
            }
        }
        return list;
    }

    private static List<CityResource> getAvailableResources() {
        List<CityResource> list = new ArrayList<>();
        for (CityResource r : CityResource.values()) {
            if (r.isAvailable()) {
                list.add(r);
            }
        }
        return list;
    }

    private static String formatSeconds(int totalSeconds) {
        int min = Math.max(0, totalSeconds) / 60;
        int sec = Math.max(0, totalSeconds) % 60;
        return min > 0 ? min + "м " + sec + "с" : sec + "с";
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
            g.drawString(this.font, Component.translatable("politmod.gui.footer_hint"), panelX + 19, barY + 7, COL_DIM, false);
        }
    }

    private void drawCard(GuiGraphics g, int x, int y, int w, int h) {
        GuiPrimitives.fillRoundedRect(g, x, y, w, h, 3, COL_CARD_BG);
        GuiPrimitives.drawRoundedOutline(g, x, y, w, h, 3, COL_BORDER);
    }

    private void drawInputFrame(GuiGraphics g, int x, int y, int w, boolean focused) {
        if (w <= 0) {
            return;
        }
        GuiPrimitives.fillRoundedRect(g, x, y, w, 18, 2, COL_CARD_INNER);
        GuiPrimitives.drawRoundedOutline(g, x, y, w, 18, 2, focused ? COL_GOLD : COL_BORDER);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!data.hasNation() && button == 0) {
            for (int i = 0; i < NationPalette.COLORS.length; i++) {
                int col = i % 12;
                int row = i / 12;
                int sx = swatchStartX + col * (SWATCH_SIZE + SWATCH_GAP);
                int sy = swatchY + row * (SWATCH_SIZE + SWATCH_GAP);
                if (mouseX >= sx && mouseX < sx + SWATCH_SIZE && mouseY >= sy && mouseY < sy + SWATCH_SIZE) {
                    this.selectedColorIndex = i;
                    return true;
                }
            }
        }

        if (data.hasNation() && activeTab == 0 && data.nation != null && data.nation.myRole().canClaim()) {
            int mapTotal = mapCellSize * PolitSyncData.GRID_SIZE;
            if (mouseX >= mapX && mouseX < mapX + mapTotal && mouseY >= mapY && mouseY < mapY + mapTotal) {
                int dx = (int) ((mouseX - mapX) / mapCellSize);
                int dz = (int) ((mouseY - mapY) / mapCellSize);
                int idx = dz * PolitSyncData.GRID_SIZE + dx;
                if (idx >= 0 && idx < data.chunkGrid.size()) {
                    PolitSyncData.ChunkCellView cell = data.chunkGrid.get(idx);
                    if (button == 0 && !cell.claimed()) {
                        ModNetwork.CHANNEL.sendToServer(new C2SChunkActionPacket(cell.chunkX(), cell.chunkZ(), true));
                        return true;
                    } else if (button == 1 && cell.ownNation()) {
                        ModNetwork.CHANNEL.sendToServer(new C2SChunkActionPacket(cell.chunkX(), cell.chunkZ(), false));
                        return true;
                    }
                }
            }
        }

        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (delta != 0) {
            int step = delta > 0 ? -1 : 1;
            int old = scrollOffset;
            scrollOffset = Math.max(0, scrollOffset + step);
            if (scrollOffset != old) {
                captureInputs();
                rebuildWidgets();
            }
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, delta);
    }

    private enum BuildingCategory {
        MILITARY("politmod.gui.buildings.cat.military", "politmod.gui.buildings.cat.military.desc", 0xFFEF4444),
        CIVILIAN("politmod.gui.buildings.cat.civilian", "politmod.gui.buildings.cat.civilian.desc", 0xFF3B82F6),
        ECONOMY("politmod.gui.buildings.cat.economy", "politmod.gui.buildings.cat.economy.desc", 0xFFE5B84B),
        FACTORIES("politmod.gui.buildings.cat.factories", "politmod.gui.buildings.cat.factories.desc", 0xFF2DD4BF);

        final String titleKey;
        final String descKey;
        final int accentColor;

        BuildingCategory(String titleKey, String descKey, int accentColor) {
            this.titleKey = titleKey;
            this.descKey = descKey;
            this.accentColor = accentColor;
        }
    }

    private enum ButtonStyle {
        GOLD,
        GREEN,
        RED,
        SLATE,
        TAB_ACTIVE,
        TAB_IDLE
    }

    private final class PolitButton extends AbstractButton {
        private final ButtonStyle style;
        private final int accentColor;
        private final Runnable onPressAction;

        PolitButton(int x, int y, int width, int height, Component message, ButtonStyle style, java.util.function.Consumer<PolitButton> onPress) {
            this(x, y, width, height, message, style, 0, onPress);
        }

        PolitButton(int x, int y, int width, int height, Component message, ButtonStyle style, int accentColor, java.util.function.Consumer<PolitButton> onPress) {
            super(x, y, width, height, message);
            this.style = style;
            this.accentColor = accentColor;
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

            if (accentColor != 0) {
                g.fill(getX() + 3, getY() + 4, getX() + 6, getY() + height - 4, accentColor);
            }

            int textX = getX() + (accentColor != 0 ? (width + 4) / 2 : width / 2);
            int textY = getY() + (height - 8) / 2;
            if (shadow) {
                g.drawCenteredString(PolitScreen.this.font, getMessage(), textX, textY, textCol);
            } else {
                int strW = PolitScreen.this.font.width(getMessage());
                g.drawString(PolitScreen.this.font, getMessage(), textX - strW / 2, textY, textCol, false);
            }
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput narration) {
            this.defaultButtonNarrationText(narration);
        }
    }
}
