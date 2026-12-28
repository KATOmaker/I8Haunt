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
 * Cria e configura os manequins do I8 com a skin real assinada pela Mojang.
 *
 * Mannequin e uma entidade de decoracao do Paper 26.3:
 * nao tem IA, nao ataca, nao coleta itens, nao quebra blocos,
 * nao sofre dano, nao tem gravidade e nao e persistente.
 */
public final class I8Entity {

    public static final String TAG = "i8haunt_entity";

    // Skin real do I8 (preta com olhos e sorriso vermelhos), assinada pela Mojang via MineSkin.
    // 100% pixel-a-pixel identica a i8-skin.png.
    public static final String DEFAULT_SKIN_VALUE =
            "ewogICJ0aW1lc3RhbXAiIDogMTc4MjE4MDUxMDExMywKICAicHJvZmlsZUlkIiA6ICJjOWZkZjFiMThhZGI0MGE3OTQwMzMyMTg3NThhZDJkMCIsCiAgInByb2ZpbGVOYW1lIiA6ICJfc3BhY2VfODAiLAogICJzaWduYXR1cmVSZXF1aXJlZCIgOiB0cnVlLAogICJ0ZXh0dXJlcyIgOiB7CiAgICAiU0tJTiIgOiB7CiAgICAgICJ1cmwiIDogImh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvMjI5NDgxZTY4YzYwZjhlZmJiNzYwMTJkMzAwMGEyMjdjOGQyMjgzY2I0OGZkNjg5Y2Q5MjJiZmY5OTIxZjcyYSIKICAgIH0KICB9Cn0=";
    public static final String DEFAULT_SKIN_SIGNATURE =
            "L5sjbqI0blDddqgQxi/mfytaey+xfvZnIaYHT66HkyFRCYafA7o4OVck49aqHqXqVJpZYPuZU70rr5zrha4kaJEqm0H7BO5XBAJFLvt1KiLQ8Ez3vVVshQO//9dg5x8vW75+F9otqu/kBKtW95rzJ5ixuD3IB3OdPvAiLd901drxMjJ8oCVLjvmXFvdwvsMjTZhP1UIRYj+htkJLXDU7jiFWBQtFvOo0wNncNeSfU2018R5+m7l3hrC4krspaz4CJo+TV+/dQLzf00SnaFeDtIirOa4tyyzTxd2+F0RWRXWuhifirutMvt7esUs2G8M69EMfPTNdI+yzZzwMSixbqxaXwMLjjeAHyv8UsGZcqantzHxa11aBKbI2F9nplGBYwedXpO+WwpQ+3T0ma1X6JiF9PR2KiRmx8cKbIbFvf7tah7IfC1x6sIXDGUZoIMppIxuR5tB8yP+CCAjqJF/EbMmZQLnxc/8lW5n8hvfpqXa1bJzmHVdRS/XOZi3qnyCjs9VwR+ET6ZdvTB5aX3dKIKVNqsfTEFaxeYbtg6k/u0jv7JBzrRqnb/Bglc9ixzA/wzT10q0P25HpuP7JvD9sgFtBirXQUVLJkodAO/54spvH/7v5azibd0234VNPLro+llmkaJls/aECPVKaCxX7lCeXpJmj1qYy3khwWJnfm4o=";

    private I8Entity() {}

    public static ResolvableProfile buildProfile(HauntConfig cfg) {
        String value = cfg.skinTexturesValue();
        String sig = cfg.skinTexturesSignature();
        // Se o config nao tiver assinatura valida (ex: config antigo), usa a skin embutida assinada
        if (value.isBlank() || sig.isBlank()) {
            value = DEFAULT_SKIN_VALUE;
            sig = DEFAULT_SKIN_SIGNATURE;
        }
        ResolvableProfile.Builder builder = ResolvableProfile.resolvableProfile()
                .name(cfg.entityName())
                .uuid(cfg.profileUuid())
                .addProperty(new ProfileProperty("textures", value, sig));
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
                        parts.setLeftSleeveEnabled(true);
                        parts.setRightSleeveEnabled(true);
                        parts.setLeftPantsEnabled(true);
                        parts.setRightPantsEnabled(true);
                        entity.setSkinParts(parts);
                    }
                    entity.addScoreboardTag(TAG);
                });
    }

    public static boolean isHauntEntity(Entity entity) {
        return entity != null && entity.getScoreboardTags().contains(TAG);
    }
}
