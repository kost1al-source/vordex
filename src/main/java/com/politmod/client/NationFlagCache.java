package com.politmod.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.politmod.PolitMod;
import com.politmod.data.Nation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Клиентский кэш текстур кастомных флагов наций и диалог выбора/сжатия PNG/JPG.
 */
public final class NationFlagCache {
    public static final int FLAG_WIDTH = 32;
    public static final int FLAG_HEIGHT = 20;

    private record CachedFlag(int hash, ResourceLocation location) {}

    private static final Map<String, CachedFlag> CACHE = new HashMap<>();

    private NationFlagCache() {
    }

    public static ResourceLocation getOrCreate(UUID nationId, byte[] pngBytes) {
        String key = nationId != null ? nationId.toString() : "preview";
        return getOrCreate(key, pngBytes);
    }

    public static ResourceLocation getOrCreate(String key, byte[] pngBytes) {
        if (pngBytes == null || pngBytes.length == 0) {
            return null;
        }
        int hash = Arrays.hashCode(pngBytes);
        CachedFlag existing = CACHE.get(key);
        if (existing != null && existing.hash() == hash) {
            return existing.location();
        }

        try (ByteArrayInputStream in = new ByteArrayInputStream(pngBytes)) {
            NativeImage nativeImage = NativeImage.read(in);
            DynamicTexture texture = new DynamicTexture(nativeImage);
            String safeKey = key.replaceAll("[^a-zA-Z0-9_\\-]", "_").toLowerCase();
            ResourceLocation loc = new ResourceLocation(PolitMod.MODID, "dynamic_flag_" + safeKey);
            Minecraft.getInstance().getTextureManager().register(loc, texture);
            CACHE.put(key, new CachedFlag(hash, loc));
            return loc;
        } catch (Exception e) {
            return null;
        }
    }

    public static void invalidatePreview() {
        CACHE.remove("preview");
    }

    /**
     * Открывает системный диалог выбора изображения и сжимает его до 32x20 PNG <= 8192 байт.
     * Возвращает null, если пользователь отменил выбор или файл не удалось прочитать.
     */
    public static byte[] openFlagFilePicker() {
        String selectedPath;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            PointerBuffer filters = stack.mallocPointer(3);
            filters.put(stack.UTF8("*.png"));
            filters.put(stack.UTF8("*.jpg"));
            filters.put(stack.UTF8("*.jpeg"));
            filters.flip();
            selectedPath = TinyFileDialogs.tinyfd_openFileDialog(
                    "Выберите флаг (PNG/JPG)",
                    "",
                    filters,
                    "Изображения (*.png, *.jpg)",
                    false
            );
        } catch (Throwable t) {
            return null;
        }

        if (selectedPath == null || selectedPath.isBlank()) {
            return null;
        }

        try {
            BufferedImage src = ImageIO.read(new File(selectedPath));
            if (src == null) {
                return null;
            }
            BufferedImage scaled = new BufferedImage(FLAG_WIDTH, FLAG_HEIGHT, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = scaled.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.drawImage(src, 0, 0, FLAG_WIDTH, FLAG_HEIGHT, null);
            g.dispose();

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(scaled, "PNG", out);
            byte[] bytes = out.toByteArray();
            if (bytes.length > Nation.MAX_FLAG_BYTES) {
                return null;
            }
            return bytes;
        } catch (Exception e) {
            return null;
        }
    }
}
