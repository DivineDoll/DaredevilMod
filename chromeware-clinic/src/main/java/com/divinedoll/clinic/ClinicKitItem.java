package com.divinedoll.clinic;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

import java.util.Optional;

/** Coloca de un clic una clínica de cirugía ya armada y conectada. */
public class ClinicKitItem extends Item {
    /** Tamaño de la clínica (x, y, z). */
    private static final int SX = 4, SY = 2, SZ = 3;

    public ClinicKitItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Level level = ctx.getLevel();
        Player player = ctx.getPlayer();
        BlockPos origin = ctx.getClickedPos().relative(ctx.getClickedFace());

        // La estructura se coloca igual siempre (sin rotar), porque el brazo guarda sus
        // puntos de interacción en coordenadas relativas.
        for (int x = 0; x < SX; x++) {
            for (int y = 0; y < SY; y++) {
                for (int z = 0; z < SZ; z++) {
                    BlockState s = level.getBlockState(origin.offset(x, y, z));
                    if (!s.canBeReplaced()) {
                        if (player != null && !level.isClientSide) {
                            player.displayClientMessage(Component.translatable("message.chromeware_clinic.no_space", SX, SY, SZ), true);
                        }
                        return InteractionResult.FAIL;
                    }
                }
            }
        }

        if (level.isClientSide) return InteractionResult.SUCCESS;

        ServerLevel server = (ServerLevel) level;
        Optional<StructureTemplate> template = server.getStructureManager()
            .get(ResourceLocation.fromNamespaceAndPath(ClinicAddon.ID, "clinic"));
        if (template.isEmpty()) {
            if (player != null) {
                player.displayClientMessage(Component.translatable("message.chromeware_clinic.missing"), true);
            }
            return InteractionResult.FAIL;
        }

        StructurePlaceSettings settings = new StructurePlaceSettings().setIgnoreEntities(true);
        // 2 = avisar a los clientes; 16 = no recalcular formas, para que la silla (dos mitades) no se deshaga.
        boolean placed = template.get().placeInWorld(server, origin, origin, settings, server.getRandom(), 2 | 16);
        if (!placed) {
            if (player != null) {
                player.displayClientMessage(Component.translatable("message.chromeware_clinic.missing"), true);
            }
            return InteractionResult.FAIL;
        }

        if (player == null || !player.getAbilities().instabuild) {
            ctx.getItemInHand().shrink(1);
        }
        return InteractionResult.CONSUME;
    }
}
