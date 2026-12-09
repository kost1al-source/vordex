package com.politmod.item;

import com.politmod.data.ActionResult;
import com.politmod.data.NationSavedData;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Флаг захвата: ПКМ во вражеском чанке во время активной битвы запускает таймер захвата
 * (5 мин для обычного чанка, 30 мин для столицы с захватом радиуса 10 чанков).
 */
public class CaptureFlagItem extends Item {
    public CaptureFlagItem(Properties props) {
        super(props);
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        if (ctx.getLevel() instanceof ServerLevel serverLevel && ctx.getPlayer() instanceof ServerPlayer player) {
            triggerCapture(player, serverLevel, ctx.getClickedPos().above());
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.sidedSuccess(ctx.getLevel().isClientSide());
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level instanceof ServerLevel serverLevel && player instanceof ServerPlayer serverPlayer) {
            triggerCapture(serverPlayer, serverLevel, serverPlayer.blockPosition());
            return InteractionResultHolder.success(stack);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    private void triggerCapture(ServerPlayer player, ServerLevel level, BlockPos pos) {
        ActionResult res = NationSavedData.get(level.getServer()).startChunkCapture(player, level, pos);
        player.displayClientMessage(
                res.message().copy().withStyle(res.success() ? ChatFormatting.GOLD : ChatFormatting.RED),
                false
        );
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.politmod.capture_flag.desc").withStyle(ChatFormatting.GRAY));
    }
}
