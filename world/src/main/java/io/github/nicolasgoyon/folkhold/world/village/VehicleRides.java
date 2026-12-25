package io.github.nicolasgoyon.folkhold.world.village;

import io.github.nicolasgoyon.folkhold.world.entity.FactionUnit;
import io.github.nicolasgoyon.folkhold.world.group.GroupBoats;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.neoforged.neoforge.event.entity.EntityMountEvent;

/**
 * The rides of the villagers of the faction villages and of the units of the garrisons in the vehicles: the boats
 * and the minecarts.
 *
 * <ul>
 *   <li>A vanilla boat or minecart takes each mob that touches it as a passenger. A boat that a building places at a
 *       pier (see {@code MooredBoats}) then takes a villager or an archer that walks next to it. The mob stays in the
 *       boat: it has no way to its bed or to its post.</li>
 *   <li>Such a mob gets into a vehicle only when a player or a job asks (see {@link #isAsked}): a player in the
 *       vehicle, a lead that a player holds, or a boat of a mobile group (see {@link GroupBoats}). Else the ride does
 *       not start.</li>
 *   <li>An asked ride keeps the id of its vehicle in the data of the mob (see {@link #RIDE_TAG}). Thus the ride goes
 *       on after a save and a load of the world. A mob in a vehicle with no asked ride in a saved world gets out at
 *       the load: the load starts the ride again, and this rule stops it.</li>
 * </ul>
 */
public final class VehicleRides {
    /** Key in the persistent data of a mob: the id of the vehicle of its asked ride. */
    public static final String RIDE_TAG = "folkhold_world:asked_ride";

    private VehicleRides() {
    }

    /**
     * Stops the start of a ride of a villager of a faction village or of a unit in a vehicle, when no player and no
     * job asks for it.
     *
     * @param event the event of the start of a ride
     */
    public static void onMount(EntityMountEvent event) {
        if (!event.isMounting() || event.getLevel().isClientSide()) {
            return;
        }
        Entity rider = event.getEntityMounting();
        Entity vehicle = event.getEntityBeingMounted();
        if (!(vehicle instanceof VehicleEntity) || !isVillageMob(rider)) {
            return;
        }
        if (isAsked(rider, vehicle)) {
            rider.getPersistentData().store(RIDE_TAG, UUIDUtil.CODEC, vehicle.getUUID());
        } else {
            event.setCanceled(true);
        }
    }

    /**
     * True for a villager of a faction village (see {@link VillageFolk#isVillageFolk}) or a unit of a garrison.
     *
     * @param entity the entity
     * @return true for a mob of a village
     */
    public static boolean isVillageMob(Entity entity) {
        return entity instanceof FactionUnit
                || (entity instanceof Villager villager && VillageFolk.isVillageFolk(villager));
    }

    /**
     * True if a player or a job asks for the ride of a mob in a vehicle: a player rides the vehicle, a player holds the
     * lead of the mob, the vehicle is a boat of a mobile group, or the mob has an asked ride in this vehicle (see
     * {@link #RIDE_TAG}).
     *
     * @param rider   the mob
     * @param vehicle the vehicle
     * @return true for an asked ride
     */
    public static boolean isAsked(Entity rider, Entity vehicle) {
        if (vehicle.getPersistentData().contains(GroupBoats.BOAT_TAG)
                || vehicle.getPassengers().stream().anyMatch(Player.class::isInstance)
                || (rider instanceof Mob mob && mob.getLeashHolder() instanceof Player)) {
            return true;
        }
        CompoundTag data = rider.getPersistentData();
        return data.read(RIDE_TAG, UUIDUtil.CODEC).isPresent() && data.read(RIDE_TAG, UUIDUtil.CODEC).orElseThrow().equals(vehicle.getUUID());
    }
}
