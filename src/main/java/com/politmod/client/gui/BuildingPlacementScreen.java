package com.politmod.client.gui;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import com.politmod.network.ModNetwork;
import com.politmod.network.PlacementSyncData;
import com.politmod.network.packet.C2SConfirmPlacementPacket;
import com.politmod.network.packet.C2SRequestSyncPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

import java.util.HashMap;
import java.util.Map;

/**
 * Интерактивный 3D-экран выбора места и поворота здания с настоящими текстурами блоков Minecraft.
 */
public class BuildingPlacementScreen extends Screen {
    private static final int COL_BG = 0xFF0D111A;
    private static final int COL_PANEL_TOP = 0xFF202636;
    private static final int COL_PANEL_BOT = 0xFF141824;
    private static final int COL_CARD = 0xDD151A26;
    private static final int COL_BORDER = 0xFF394258;
    private static final int COL_GOLD = 0xFFE5B84B;
    private static final int COL_TEXT = 0xFFF1F5F9;
    private static final int COL_MUTED = 0xFF9AA6BA;

    private final PlacementSyncData data;
    private final BlockState[] resolvedPalette;
    private final Map<Long, PlacementSyncData.ChunkTerrain> chunkMap = new HashMap<>();

    private int targetX;
    private int targetZ;
    private int rotationSteps = 0;

    private float camYaw = 45.0F;
    private float camPitch = 34.0F;
    private float camScale = 8.5F;

    private int viewX, viewY, viewW, viewH;
    private boolean dragging = false;

    private PlacementButton confirmBtn;

    public BuildingPlacementScreen(PlacementSyncData data) {
        super(Component.translatable("politmod.placement.title"));
        this.data = data;
        this.targetX = data.initialBlockX();
        this.targetZ = data.initialBlockZ();

        this.resolvedPalette = new BlockState[data.blockPalette().size()];
        for (int i = 0; i < data.blockPalette().size(); i++) {
            ResourceLocation rl = ResourceLocation.tryParse(data.blockPalette().get(i));
            var blk = rl != null ? BuiltInRegistries.BLOCK.get(rl) : Blocks.STONE;
            this.resolvedPalette[i] = blk != null ? blk.defaultBlockState() : Blocks.STONE.defaultBlockState();
        }
        for (PlacementSyncData.ChunkTerrain c : data.chunks()) {
            chunkMap.put(packChunk(c.chunkX(), c.chunkZ()), c);
        }
    }

    private static long packChunk(int cx, int cz) {
        return ((long) cx << 32) | (cz & 0xFFFFFFFFL);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void init() {
        super.init();
        int pad = 12;
        this.viewX = pad;
        this.viewY = 42;
        this.viewW = this.width - pad * 2;
        this.viewH = this.height - 92;

        int barY = this.height - 38;
        addRenderableWidget(new PlacementButton(pad, barY, 74, 24, Component.translatable("politmod.placement.cancel"), false,
                b -> ModNetwork.CHANNEL.sendToServer(new C2SRequestSyncPacket(true))));

        addRenderableWidget(new PlacementButton(pad + 80, barY, 96, 24, Component.translatable("politmod.placement.rotate"), false,
                b -> rotationSteps = (rotationSteps + 1) & 3));

        int navX = this.width / 2 - 66;
        addRenderableWidget(new PlacementButton(navX, barY, 30, 24, Component.literal("◀"), false, b -> moveTarget(-1, 0)));
        addRenderableWidget(new PlacementButton(navX + 34, barY, 30, 24, Component.literal("▲"), false, b -> moveTarget(0, -1)));
        addRenderableWidget(new PlacementButton(navX + 68, barY, 30, 24, Component.literal("▼"), false, b -> moveTarget(0, 1)));
        addRenderableWidget(new PlacementButton(navX + 102, barY, 30, 24, Component.literal("▶"), false, b -> moveTarget(1, 0)));

        Component confirmLabel = data.coinCost() > 0
                ? Component.translatable("politmod.placement.confirm_cost", data.coinCost())
                : Component.translatable("politmod.placement.confirm");
        this.confirmBtn = new PlacementButton(this.width - pad - 156, barY, 156, 24, confirmLabel, true, b -> {
            if (isFootprintValid()) {
                ModNetwork.CHANNEL.sendToServer(new C2SConfirmPlacementPacket(data.kind(), data.targetId(), targetX, targetZ, rotationSteps));
            }
        });
        addRenderableWidget(this.confirmBtn);
    }

    private void moveTarget(int dx, int dz) {
        this.targetX += dx;
        this.targetZ += dz;
    }

    private int getRotSizeX() {
        return (rotationSteps & 1) == 0 ? data.sizeX() : data.sizeZ();
    }

    private int getRotSizeZ() {
        return (rotationSteps & 1) == 0 ? data.sizeZ() : data.sizeX();
    }

    private boolean isBlockClaimed(int bx, int bz) {
        PlacementSyncData.ChunkTerrain c = chunkMap.get(packChunk(bx >> 4, bz >> 4));
        return c != null && c.claimed();
    }

    private boolean isFootprintValid() {
        int sx = Math.max(1, getRotSizeX());
        int sz = Math.max(1, getRotSizeZ());
        int minX = targetX - sx / 2;
        int minZ = targetZ - sz / 2;
        int maxX = minX + sx - 1;
        int maxZ = minZ + sz - 1;
        return isBlockClaimed(minX, minZ) && isBlockClaimed(maxX, minZ)
                && isBlockClaimed(minX, maxZ) && isBlockClaimed(maxX, maxZ)
                && isBlockClaimed(targetX, targetZ);
    }

    private int sampleSurfaceY(int bx, int bz) {
        PlacementSyncData.ChunkTerrain c = chunkMap.get(packChunk(bx >> 4, bz >> 4));
        if (c == null || c.heights().length < 256) return 64;
        int lx = bx & 15;
        int lz = bz & 15;
        return c.heights()[lz * 16 + lx];
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, this.width, this.height, COL_BG);

        // Шапка с градиентом
        GuiPrimitives.fillRoundedGradient(g, 0, 0, this.width, 36, 0, COL_PANEL_TOP, COL_PANEL_BOT);
        g.fill(0, 36, this.width, 37, COL_BORDER);
        g.drawString(this.font, Component.translatable("politmod.placement.header", data.title()), 14, 14, COL_GOLD, true);

        boolean valid = isFootprintValid();
        if (confirmBtn != null) {
            confirmBtn.active = valid;
        }
        String coordStr = String.format("X:%d  Z:%d  |  Чанк [%d, %d]  |  %d°", targetX, targetZ, targetX >> 4, targetZ >> 4, rotationSteps * 90);
        g.drawString(this.font, coordStr, this.width - 14 - this.font.width(coordStr), 14, valid ? 0xFF4ADE80 : 0xFFEF4444, false);

        // Рамка 3D-вьюпорта
        GuiPrimitives.fillRoundedRect(g, viewX - 1, viewY - 1, viewW + 2, viewH + 2, 5, 0xFF090C12);
        GuiPrimitives.drawRoundedOutline(g, viewX - 1, viewY - 1, viewW + 2, viewH + 2, 5, valid ? COL_BORDER : 0xFF991B1B);

        g.enableScissor(viewX, viewY, viewX + viewW, viewY + viewH);
        render3DTexturedScene(g, valid);
        g.disableScissor();

        // Инфо-карточка в левом верхнем углу вьюпорта
        int infoW = 148;
        int infoH = 54;
        GuiPrimitives.fillRoundedRect(g, viewX + 8, viewY + 8, infoW, infoH, 4, COL_CARD);
        GuiPrimitives.drawRoundedOutline(g, viewX + 8, viewY + 8, infoW, infoH, 4, COL_BORDER);
        g.drawString(this.font, String.format("Размер: %dx%dx%d", getRotSizeX(), data.sizeY(), getRotSizeZ()), viewX + 16, viewY + 15, COL_TEXT, false);
        g.drawString(this.font, String.format("Чанков: %d | Блоков: %d", data.chunks().size(), data.blocks().size()), viewX + 16, viewY + 28, COL_MUTED, false);
        g.drawString(this.font, valid ? "✔ Можно строить" : "✕ За границей привата", viewX + 16, viewY + 41, valid ? 0xFF4ADE80 : 0xFFEF4444, false);

        // Нижняя подсказка вьюпорта
        g.drawString(this.font, Component.translatable("politmod.placement.hint"), viewX + 10, viewY + viewH - 15, COL_MUTED, false);

        super.render(g, mouseX, mouseY, partialTick);
    }

    private void render3DTexturedScene(GuiGraphics g, boolean valid) {
        int baseY = sampleSurfaceY(targetX, targetZ);
        Minecraft mc = Minecraft.getInstance();
        BlockRenderDispatcher blockRenderer = mc.getBlockRenderer();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();

        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(viewX + viewW * 0.5F, viewY + viewH * 0.56F, 500.0F);
        pose.scale(camScale, -camScale, camScale);
        pose.mulPose(Axis.XP.rotationDegrees(camPitch));
        pose.mulPose(Axis.YP.rotationDegrees(camYaw));

        RenderSystem.enableDepthTest();
        Lighting.setupFor3DItems();

        int renderRadius = 24;
        BlockState fillerStone = Blocks.COBBLESTONE.defaultBlockState();
        BlockState fillerDirt = Blocks.DIRT.defaultBlockState();

        // 1. Рендер поблочного 16x16 рельефа с заполнением вертикальных стен/склонов (без дыр!)
        for (PlacementSyncData.ChunkTerrain c : data.chunks()) {
            int cxWorld = c.chunkX() * 16;
            int czWorld = c.chunkZ() * 16;
            if (cxWorld + 15 < targetX - renderRadius || cxWorld > targetX + renderRadius
                    || czWorld + 15 < targetZ - renderRadius || czWorld > targetZ + renderRadius) {
                continue;
            }
            int[] heights = c.heights();
            int[] indices = c.blockIndices();
            if (heights.length < 256 || indices.length < 256) continue;

            for (int lz = 0; lz < 16; lz++) {
                int wz = czWorld + lz;
                if (Math.abs(wz - targetZ) > renderRadius) continue;
                for (int lx = 0; lx < 16; lx++) {
                    int wx = cxWorld + lx;
                    if (Math.abs(wx - targetX) > renderRadius) continue;

                    int idx = lz * 16 + lx;
                    int rawY = heights[idx];
                    int h = rawY - baseY;
                    int bIdx = indices[idx];
                    BlockState state = (bIdx >= 0 && bIdx < resolvedPalette.length) ? resolvedPalette[bIdx] : Blocks.GRASS_BLOCK.defaultBlockState();

                    // Ищем минимальную высоту среди 4 соседей, чтобы закрыть все стенки домов и обрывов
                    int minNeighborY = Math.min(
                            Math.min(sampleSurfaceY(wx - 1, wz), sampleSurfaceY(wx + 1, wz)),
                            Math.min(sampleSurfaceY(wx, wz - 1), sampleSurfaceY(wx, wz + 1))
                    );
                    int fillDown = Math.max(1, Math.min(8, rawY - minNeighborY));

                    float relX = wx - targetX - 0.5F;
                    float relY = h - 1.0F;
                    float relZ = wz - targetZ - 0.5F;

                    pose.pushPose();
                    pose.translate(relX, relY, relZ);
                    blockRenderer.renderSingleBlock(state, pose, buffers, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
                    for (int d = 1; d <= fillDown; d++) {
                        pose.translate(0.0F, -1.0F, 0.0F);
                        BlockState fillState = (d == 1 && !state.is(Blocks.GRASS_BLOCK)) ? state : (d <= 2 ? fillerDirt : fillerStone);
                        blockRenderer.renderSingleBlock(fillState, pose, buffers, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
                    }
                    pose.popPose();
                }
            }
        }

        // 2. Рендер настоящих блоков здания из .nbt
        int sx = Math.max(1, getRotSizeX());
        int sz = Math.max(1, getRotSizeZ());
        int originOffX = -sx / 2;
        int originOffZ = -sz / 2;

        for (PlacementSyncData.PreviewBlock b : data.blocks()) {
            int pIdx = b.paletteIdx();
            if (pIdx < 0 || pIdx >= resolvedPalette.length) continue;
            BlockState state = resolvedPalette[pIdx];
            if (state.isAir()) continue;

            int rx = transformX(b.dx(), b.dz(), data.sizeX(), data.sizeZ(), rotationSteps);
            int rz = transformZ(b.dx(), b.dz(), data.sizeX(), data.sizeZ(), rotationSteps);
            pose.pushPose();
            pose.translate(originOffX + rx - 0.5F, b.dy(), originOffZ + rz - 0.5F);
            blockRenderer.renderSingleBlock(state, pose, buffers, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }

        buffers.endBatch();

        // 3. Аккуратная тонкая рамка по периметру основания здания (без перекрытия стен)
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.getBuilder();
        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        Matrix4f mat = pose.last().pose();

        int borderCol = valid ? 0xCC4ADE80 : 0xDDFF4444;
        float fx0 = originOffX - 0.55F;
        float fz0 = originOffZ - 0.55F;
        float fx1 = originOffX + sx - 0.45F;
        float fz1 = originOffZ + sz - 0.45F;
        float t = 0.14F;
        float fy = 0.03F;
        emitFlatQuad(buf, mat, fx0, fy, fz0, fx1, fz0 + t, borderCol);
        emitFlatQuad(buf, mat, fx0, fy, fz1 - t, fx1, fz1, borderCol);
        emitFlatQuad(buf, mat, fx0, fy, fz0, fx0 + t, fz1, borderCol);
        emitFlatQuad(buf, mat, fx1 - t, fy, fz0, fx1, fz1, borderCol);

        tess.end();
        RenderSystem.disableBlend();
        RenderSystem.disableDepthTest();
        Lighting.setupForFlatItems();
        pose.popPose();
    }

    private static void emitFlatQuad(BufferBuilder buf, Matrix4f m, float x0, float y, float z0, float x1, float z1, int argb) {
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;
        buf.vertex(m, x0, y, z0).color(r, g, b, a).endVertex();
        buf.vertex(m, x0, y, z1).color(r, g, b, a).endVertex();
        buf.vertex(m, x1, y, z1).color(r, g, b, a).endVertex();
        buf.vertex(m, x1, y, z0).color(r, g, b, a).endVertex();
    }

    private static int transformX(int dx, int dz, int sx, int sz, int rot) {
        return switch (rot & 3) {
            case 1 -> (sz - 1) - dz;
            case 2 -> (sx - 1) - dx;
            case 3 -> dz;
            default -> dx;
        };
    }

    private static int transformZ(int dx, int dz, int sx, int sz, int rot) {
        return switch (rot & 3) {
            case 1 -> dx;
            case 2 -> (sz - 1) - dz;
            case 3 -> (sx - 1) - dx;
            default -> dz;
        };
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && mouseX >= viewX && mouseX <= viewX + viewW && mouseY >= viewY && mouseY <= viewY + viewH) {
            dragging = true;
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        dragging = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (dragging) {
            camYaw += (float) dragX * 0.65F;
            camPitch = Math.max(12.0F, Math.min(82.0F, camPitch + (float) dragY * 0.5F));
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        camScale = Math.max(4.0F, Math.min(22.0F, camScale + (float) delta * 0.8F));
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_W || keyCode == GLFW.GLFW_KEY_UP) { moveTarget(0, -1); return true; }
        if (keyCode == GLFW.GLFW_KEY_S || keyCode == GLFW.GLFW_KEY_DOWN) { moveTarget(0, 1); return true; }
        if (keyCode == GLFW.GLFW_KEY_A || keyCode == GLFW.GLFW_KEY_LEFT) { moveTarget(-1, 0); return true; }
        if (keyCode == GLFW.GLFW_KEY_D || keyCode == GLFW.GLFW_KEY_RIGHT) { moveTarget(1, 0); return true; }
        if (keyCode == GLFW.GLFW_KEY_R) { rotationSteps = (rotationSteps + 1) & 3; return true; }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private final class PlacementButton extends AbstractButton {
        private final boolean accent;
        private final java.util.function.Consumer<PlacementButton> onPress;

        PlacementButton(int x, int y, int w, int h, Component msg, boolean accent, java.util.function.Consumer<PlacementButton> onPress) {
            super(x, y, w, h, msg);
            this.accent = accent;
            this.onPress = onPress;
        }

        @Override
        public void onPress() {
            onPress.accept(this);
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            int fill = !this.active ? 0xFF1A1F2B : (accent ? (isHoveredOrFocused() ? 0xFF7A5D20 : 0xFF5A4417) : (isHoveredOrFocused() ? 0xFF2B3449 : COL_CARD));
            int border = !this.active ? 0xFF2D364A : (accent ? COL_GOLD : (isHoveredOrFocused() ? COL_GOLD : COL_BORDER));
            int textCol = !this.active ? 0xFF64748B : COL_TEXT;
            GuiPrimitives.fillRoundedRect(g, getX(), getY(), getWidth(), getHeight(), 3, fill);
            GuiPrimitives.drawRoundedOutline(g, getX(), getY(), getWidth(), getHeight(), 3, border);
            int tw = font.width(getMessage());
            g.drawString(font, getMessage(), getX() + (getWidth() - tw) / 2, getY() + (getHeight() - 8) / 2, textCol, false);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }
}
