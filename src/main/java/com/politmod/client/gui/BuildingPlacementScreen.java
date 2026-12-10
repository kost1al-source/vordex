package com.politmod.client.gui;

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
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

import java.util.HashMap;
import java.util.Map;

/**
 * Интерактивный 3D-экран выбора места и поворота здания на заприваченных чанках нации.
 */
public class BuildingPlacementScreen extends Screen {
    private static final int COL_BG = 0xFF111622;
    private static final int COL_CARD = 0xFF171C28;
    private static final int COL_BORDER = 0xFF394258;
    private static final int COL_GOLD = 0xFFE5B84B;
    private static final int COL_TEXT = 0xFFF1F5F9;
    private static final int COL_MUTED = 0xFF9AA6BA;

    private final PlacementSyncData data;
    private final Map<Long, PlacementSyncData.ChunkTerrain> chunkMap = new HashMap<>();

    private int targetX;
    private int targetZ;
    private int rotationSteps = 0; // 0=0, 1=90, 2=180, 3=270

    private float camYaw = 45.0F;
    private float camPitch = 36.0F;
    private float camScale = 5.5F;

    private int viewX, viewY, viewW, viewH;
    private boolean dragging = false;

    private PlacementButton confirmBtn;

    public BuildingPlacementScreen(PlacementSyncData data) {
        super(Component.translatable("politmod.placement.title"));
        this.data = data;
        this.targetX = data.initialBlockX();
        this.targetZ = data.initialBlockZ();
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
        this.viewY = 38;
        this.viewW = this.width - pad * 2;
        this.viewH = this.height - 86;

        int barY = this.height - 36;
        addRenderableWidget(new PlacementButton(pad, barY, 74, 22, Component.translatable("politmod.placement.cancel"), false,
                b -> ModNetwork.CHANNEL.sendToServer(new C2SRequestSyncPacket(true))));

        addRenderableWidget(new PlacementButton(pad + 82, barY, 92, 22, Component.translatable("politmod.placement.rotate"), false,
                b -> rotationSteps = (rotationSteps + 1) & 3));

        // Сдвиг позиции кнопками
        int navX = this.width / 2 - 70;
        addRenderableWidget(new PlacementButton(navX, barY, 28, 22, Component.literal("◀"), false, b -> moveTarget(-2, 0)));
        addRenderableWidget(new PlacementButton(navX + 32, barY, 28, 22, Component.literal("▲"), false, b -> moveTarget(0, -2)));
        addRenderableWidget(new PlacementButton(navX + 64, barY, 28, 22, Component.literal("▼"), false, b -> moveTarget(0, 2)));
        addRenderableWidget(new PlacementButton(navX + 96, barY, 28, 22, Component.literal("▶"), false, b -> moveTarget(2, 0)));

        Component confirmLabel = data.coinCost() > 0
                ? Component.translatable("politmod.placement.confirm_cost", data.coinCost())
                : Component.translatable("politmod.placement.confirm");
        this.confirmBtn = new PlacementButton(this.width - pad - 150, barY, 150, 22, confirmLabel, true, b -> {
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
        return chunkMap.containsKey(packChunk(bx >> 4, bz >> 4));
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
        if (c == null) return 64;
        int lx = Math.max(0, Math.min(7, (bx & 15) >> 1));
        int lz = Math.max(0, Math.min(7, (bz & 15) >> 1));
        return c.heights()[lz * 8 + lx];
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(g);
        g.fill(0, 0, this.width, this.height, COL_BG);

        // Верхняя полоса
        g.fill(0, 0, this.width, 32, COL_CARD);
        g.fill(0, 32, this.width, 33, COL_BORDER);
        g.drawString(this.font, Component.translatable("politmod.placement.header", data.title()), 14, 12, COL_GOLD, true);

        boolean valid = isFootprintValid();
        if (confirmBtn != null) {
            confirmBtn.active = valid;
        }
        String coordStr = String.format("X:%d  Z:%d  (%d°)", targetX, targetZ, rotationSteps * 90);
        g.drawString(this.font, coordStr, this.width - 14 - this.font.width(coordStr), 12, valid ? 0xFF4ADE80 : 0xFFEF4444, false);

        // Рамка 3D-вьюпорта
        GuiPrimitives.fillRoundedRect(g, viewX - 1, viewY - 1, viewW + 2, viewH + 2, 4, 0xFF0A0D14);
        GuiPrimitives.drawRoundedOutline(g, viewX - 1, viewY - 1, viewW + 2, viewH + 2, 4, COL_BORDER);

        g.enableScissor(viewX, viewY, viewX + viewW, viewY + viewH);
        render3DScene(g, valid);
        g.disableScissor();

        // Подсказки поверх вьюпорта
        g.drawString(this.font, Component.translatable("politmod.placement.hint"), viewX + 10, viewY + viewH - 16, COL_MUTED, false);
        if (!valid) {
            g.drawCenteredString(this.font, Component.translatable("politmod.placement.out_of_bounds"), this.width / 2, viewY + 10, 0xFFEF4444);
        }

        super.render(g, mouseX, mouseY, partialTick);
    }

    private void render3DScene(GuiGraphics g, boolean valid) {
        int baseY = sampleSurfaceY(targetX, targetZ);

        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(viewX + viewW * 0.5F, viewY + viewH * 0.54F, 400.0F);
        pose.scale(camScale, -camScale, camScale);
        pose.mulPose(Axis.XP.rotationDegrees(camPitch));
        pose.mulPose(Axis.YP.rotationDegrees(camYaw));

        RenderSystem.enableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.getBuilder();
        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        Matrix4f mat = pose.last().pose();

        // 1. Рендер поверхности заприваченных чанков
        for (PlacementSyncData.ChunkTerrain c : data.chunks()) {
            int cxWorld = c.chunkX() * 16;
            int czWorld = c.chunkZ() * 16;
            if (Math.abs(cxWorld + 8 - targetX) > 48 || Math.abs(czWorld + 8 - targetZ) > 48) {
                continue;
            }
            for (int lz = 0; lz < 8; lz++) {
                for (int lx = 0; lx < 8; lx++) {
                    int idx = lz * 8 + lx;
                    int h = c.heights()[idx] - baseY;
                    int col = 0xFF000000 | (c.colors()[idx] & 0xFFFFFF);
                    // Лёгкая подсветка границы чанка
                    if (lx == 0 || lz == 0) {
                        col = blendTint(col, 0xFFE5B84B, 0.22F);
                    }
                    float x0 = (cxWorld + lx * 2) - targetX;
                    float z0 = (czWorld + lz * 2) - targetZ;
                    float yTop = h;
                    float yBot = Math.max(-18.0F, yTop - 3.0F);
                    emitBox(buf, mat, x0, yBot, z0, x0 + 2.0F, yTop, z0 + 2.0F, col);
                }
            }
        }

        // 2. Рендер 3D-призрака здания из .nbt
        int sx = Math.max(1, getRotSizeX());
        int sz = Math.max(1, getRotSizeZ());
        int originOffX = -sx / 2;
        int originOffZ = -sz / 2;
        int tint = valid ? 0xFF4ADE80 : 0xFFEF4444;

        for (PlacementSyncData.PreviewBlock b : data.blocks()) {
            int rx = transformX(b.dx(), b.dz(), data.sizeX(), data.sizeZ(), rotationSteps);
            int rz = transformZ(b.dx(), b.dz(), data.sizeX(), data.sizeZ(), rotationSteps);
            float bx = originOffX + rx;
            float by = b.dy();
            float bz = originOffZ + rz;
            int col = blendTint(b.argb(), tint, valid ? 0.18F : 0.45F);
            emitBox(buf, mat, bx, by, bz, bx + 1.0F, by + 1.0F, bz + 1.0F, col);
        }

        tess.end();
        RenderSystem.disableBlend();
        RenderSystem.disableDepthTest();
        pose.popPose();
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

    private static int blendTint(int baseArgb, int tintArgb, float factor) {
        int a = (baseArgb >>> 24) & 0xFF;
        int r = (int) (((baseArgb >>> 16) & 0xFF) * (1 - factor) + ((tintArgb >>> 16) & 0xFF) * factor);
        int g = (int) (((baseArgb >>> 8) & 0xFF) * (1 - factor) + ((tintArgb >>> 8) & 0xFF) * factor);
        int b = (int) ((baseArgb & 0xFF) * (1 - factor) + (tintArgb & 0xFF) * factor);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static void emitBox(BufferBuilder buf, Matrix4f m, float x0, float y0, float z0, float x1, float y1, float z1, int argb) {
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;

        // Верх (+Y) — самый светлый
        quad(buf, m, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, r, g, b, a);
        // Низ (-Y)
        int rD = (int) (r * 0.55F), gD = (int) (g * 0.55F), bD = (int) (b * 0.55F);
        quad(buf, m, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, rD, gD, bD, a);
        // Север (-Z) и Юг (+Z)
        int rNS = (int) (r * 0.78F), gNS = (int) (g * 0.78F), bNS = (int) (b * 0.78F);
        quad(buf, m, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0, rNS, gNS, bNS, a);
        quad(buf, m, x1, y0, z1, x1, y1, z1, x0, y1, z1, x0, y0, z1, rNS, gNS, bNS, a);
        // Запад (-X) и Восток (+X)
        int rEW = (int) (r * 0.68F), gEW = (int) (g * 0.68F), bEW = (int) (b * 0.68F);
        quad(buf, m, x0, y0, z1, x0, y1, z1, x0, y1, z0, x0, y0, z0, rEW, gEW, bEW, a);
        quad(buf, m, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1, rEW, gEW, bEW, a);
    }

    private static void quad(BufferBuilder buf, Matrix4f m,
                             float x1, float y1, float z1,
                             float x2, float y2, float z2,
                             float x3, float y3, float z3,
                             float x4, float y4, float z4,
                             int r, int g, int b, int a) {
        buf.vertex(m, x1, y1, z1).color(r, g, b, a).endVertex();
        buf.vertex(m, x2, y2, z2).color(r, g, b, a).endVertex();
        buf.vertex(m, x3, y3, z3).color(r, g, b, a).endVertex();
        buf.vertex(m, x4, y4, z4).color(r, g, b, a).endVertex();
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
            camPitch = Math.max(10.0F, Math.min(82.0F, camPitch + (float) dragY * 0.5F));
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        camScale = Math.max(2.0F, Math.min(18.0F, camScale + (float) delta * 0.6F));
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
