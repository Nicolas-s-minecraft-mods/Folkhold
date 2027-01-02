package io.github.nicolasgoyon.folkhold.core.sound;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

/** Sounds that only one player hears. */
public final class PlayerSounds {
    private PlayerSounds() {
    }

    /**
     * Plays a sound at the position of a player. Only this player hears the sound.
     *
     * @param player the player
     * @param sound  the sound
     * @param source the sound category, for the volume settings of the player
     * @param volume the volume
     * @param pitch  the pitch
     */
    public static void play(ServerPlayer player, SoundEvent sound, SoundSource source, float volume, float pitch) {
        player.connection.send(new ClientboundSoundPacket(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound), source,
                player.getX(), player.getY(), player.getZ(), volume, pitch, player.getRandom().nextLong()));
    }
}
