package com.example.breakdancemobs;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.EntityHitResult;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Клиентский мод (одиночная игра): любой моб, на которого вы смотрите,
 * начинает танцевать брейк-данс — крутится и подпрыгивает. Танец идёт ещё
 * 5 секунд после того, как вы отвели взгляд. Мобы во время танца не атакуют.
 */
public class BreakdanceMobs implements ClientModInitializer {

    private static final int DURATION = 100; // тиков танца после последнего взгляда (5 сек)

    // id моба -> сколько тиков танца осталось. Используется только в потоке сервера.
    private final Map<Integer, Integer> dancing = new HashMap<>();

    @Override
    public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    private void tick(Minecraft mc) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (mc.player == null || server == null || mc.isPaused()) return;

        int lookedId = -1;
        if (mc.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof Mob mob) {
            lookedId = mob.getId();
        }
        final int id = lookedId;

        server.execute(() -> {
            if (id != -1) dancing.put(id, DURATION);
            step(server);
        });
    }

    private void step(MinecraftServer server) {
        Iterator<Map.Entry<Integer, Integer>> it = dancing.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, Integer> e = it.next();
            Mob mob = find(server, e.getKey());
            if (mob == null || !mob.isAlive()) { it.remove(); continue; }
            int left = e.getValue() - 1;
            if (left <= 0) { it.remove(); continue; }
            e.setValue(left);
            dance(mob, DURATION - left);
        }
    }

    private static Mob find(MinecraftServer server, int id) {
        for (ServerLevel level : server.getAllLevels()) {
            Entity en = level.getEntity(id);
            if (en instanceof Mob m) return m;
        }
        return null;
    }

    private static void dance(Mob mob, int t) {
        mob.setTarget(null); // во время танца никого не атакует

        // вращение
        float spin = mob.getYRot() + 45f;
        mob.setYRot(spin);
        mob.setYHeadRot(spin);
        mob.setYBodyRot(spin);

        // подпрыгивания на месте
        double vy = mob.getDeltaMovement().y;
        if (mob.onGround() && t % 12 == 0) vy = 0.32;
        mob.setDeltaMovement(0.0, vy, 0.0);

        // музыкальные ноты над головой
        if (t % 10 == 0 && mob.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.NOTE,
                    mob.getX(), mob.getY() + mob.getBbHeight() + 0.3, mob.getZ(),
                    1, 0.2, 0.1, 0.2, 1.0);
        }
    }
}
