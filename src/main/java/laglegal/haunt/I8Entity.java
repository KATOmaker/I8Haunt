package laglegal.haunt;

import com.destroystokyo.paper.SkinParts;
import com.destroystokyo.paper.profile.ProfileProperty;
import io.papermc.paper.datacomponent.item.ResolvableProfile;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Pose;
import org.bukkit.event.entity.CreatureSpawnEvent;

/**
 * Cria e configura os manequins do I8.
 *
 * Mannequin e uma entidade de decoracao do Paper 26.3:
 * nao tem IA, nao ataca, nao coleta itens, nao quebra blocos,
 * nao sofre dano, nao tem gravidade e nao e persistente.
 */
public final class I8Entity {

    public static final String TAG = "i8haunt_entity";

    private I8Entity() {}

    public static ResolvableProfile buildProfile(HauntConfig cfg) {
        ResolvableProfile.Builder builder = ResolvableProfile.resolvableProfile()
                .name(cfg.entityName())
                .uuid(cfg.profileUuid());
        if (!cfg.skinTexturesValue().isBlank()) {
            String sig = cfg.skinTexturesSignature();
            ProfileProperty prop = sig.isBlank()
                    ? new ProfileProperty("textures", cfg.skinTexturesValue())
                    : new ProfileProperty("textures", cfg.skinTexturesValue(), sig);
            builder.addProperty(prop);
        }
        return builder.build();
    }

    public static Mannequin spawn(Location location, float yaw, HauntConfig cfg,
                                  ResolvableProfile profile, Pose pose) {
        return location.getWorld().spawn(location, Mannequin.class,
                CreatureSpawnEvent.SpawnReason.CUSTOM, false, entity -> {
                    entity.setProfile(profile);
                    entity.customName(Component.text(cfg.entityName()));
                    entity.setCustomNameVisible(cfg.showName());
                    entity.setDescription(Component.text(cfg.entityName()));
                    entity.setImmovable(true);
                    entity.setAI(false);
                    entity.setGravity(false);
                    entity.setInvulnerable(true);
                    entity.setSilent(true);
                    entity.setPersistent(false);
                    entity.setInvisible(false);
                    entity.setGlowing(false);
                    entity.setPose(pose, false);
                    entity.setRotation(yaw, 0f);
                    SkinParts.Mutable parts = entity.getSkinParts();
                    if (parts != null) {
                        parts.setCapeEnabled(cfg.cape());
                        parts.setJacketEnabled(cfg.jacket());
                        parts.setHatsEnabled(cfg.hats());
                        entity.setSkinParts(parts);
                    }
                    entity.addScoreboardTag(TAG);
                });
    }

    public static boolean isHauntEntity(Entity entity) {
        return entity != null && entity.getScoreboardTags().contains(TAG);
    }
}
