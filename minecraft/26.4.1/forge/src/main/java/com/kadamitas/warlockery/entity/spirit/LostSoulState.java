package com.kadamitas.warlockery.entity.spirit;

import com.kadamitas.warlockery.entity.behavior.MobAnchor;
import com.kadamitas.warlockery.entity.behavior.Ticks;
import com.kadamitas.warlockery.entity.spirit.ApparitionEpisodeRules.EpisodeCadence;
import com.kadamitas.warlockery.entity.spirit.LostSoulRules.Phase;
import com.kadamitas.warlockery.util.DataParsing;
import java.util.Locale;
import java.util.Objects;
import net.minecraft.nbt.CompoundTag;

/**
 * Versioned, fixed-cardinality Lost Soul semantics. Exactly one memorial anchor and one episode
 * may exist. Every duration is a remaining loaded-active tick count, never an absolute world
 * deadline, so unloading pauses meaning instead of expiring it. No path, live entity reference,
 * collection, line-of-sight cache, owner copy, or client fact is ever stored: the one owner
 * authority stays the generic {@link CreatureBehaviorState} UUID.
 */
public record LostSoulState(
    int schemaVersion,
    Phase phase,
    MobAnchor anchor,
    Episode episode,
    EpisodeCadence cadence
) {
    public static final int SCHEMA_VERSION = 1;

    public LostSoulState {
        phase = Objects.requireNonNull(phase, "phase");
        anchor = Objects.requireNonNull(anchor, "anchor");
        episode = Objects.requireNonNull(episode, "episode");
        cadence = Objects.requireNonNull(cadence, "cadence").bounded(LostSoulRules.COOLDOWN_TICKS);
    }

    public record Episode(
        int remainingTicks,
        int petitionRemainingTicks,
        int settleRemainingTicks,
        int pulseRemainingTicks,
        int pulsesEmitted
    ) {
        public Episode {
            remainingTicks = Ticks.clampRemaining(remainingTicks, LostSoulRules.EPISODE_TICKS);
            petitionRemainingTicks =
                Ticks.clampRemaining(petitionRemainingTicks, LostSoulRules.PETITION_TICKS);
            settleRemainingTicks =
                Ticks.clampRemaining(settleRemainingTicks, LostSoulRules.SETTLE_TICKS);
            pulseRemainingTicks = Ticks.clampRemaining(
                pulseRemainingTicks, LostSoulRules.PETITION_PULSE_INTERVAL_TICKS
            );
            pulsesEmitted = Math.clamp(pulsesEmitted, 0, LostSoulRules.MAX_PETITION_PULSES);
            if (remainingTicks <= 0) {
                petitionRemainingTicks = 0;
                settleRemainingTicks = 0;
                pulseRemainingTicks = 0;
                pulsesEmitted = 0;
            }
        }

        public static Episode none() {
            return new Episode(0, 0, 0, 0, 0);
        }

        public static Episode started() {
            return new Episode(LostSoulRules.EPISODE_TICKS, 0, 0,
                LostSoulRules.PETITION_PULSE_INTERVAL_TICKS, 0);
        }

        public boolean active() {
            return remainingTicks > 0;
        }
    }

    public static LostSoulState empty() {
        return new LostSoulState(SCHEMA_VERSION, Phase.WANDER, MobAnchor.none(),
            Episode.none(), EpisodeCadence.READY);
    }

    /**
     * The canonical constructor deliberately performs no phase reconciliation. Every phase here
     * is ended by exactly one tick branch in {@link LostSoulRuntime}, and a constructor that
     * silently rewrote a phase would race those branches: an expired episode would leave WANDER
     * before {@code endEpisodeIfRequired} could observe the expiry, so the anchor would never be
     * released and the cooldown would never be armed. Structural nonsense is still safe, because
     * every attention branch runs {@code endEpisodeIfRequired} before it dereferences an anchor,
     * and an absent anchor ends the episode through {@code EpisodeEnd.ANCHOR_LOST}.
     */
    public LostSoulState withPhase(final Phase updated) {
        return new LostSoulState(schemaVersion, updated, anchor, episode, cadence);
    }

    public LostSoulState withAnchor(final MobAnchor updated) {
        return new LostSoulState(schemaVersion, phase, updated, episode, cadence);
    }

    public LostSoulState withEpisode(final Episode updated) {
        return new LostSoulState(schemaVersion, phase, anchor, updated, cadence);
    }

    public LostSoulState withCadence(final EpisodeCadence updated) {
        if (updated == cadence) return this;
        return new LostSoulState(schemaVersion, phase, anchor, episode, updated);
    }

    /** Ends the episode, clears the anchor and starts the cooldown without touching ownership. */
    public LostSoulState endEpisode() {
        return withAnchor(MobAnchor.none())
            .withEpisode(Episode.none())
            .withCadence(new EpisodeCadence(LostSoulRules.COOLDOWN_TICKS, 0, cadence.routeRetryTicks()))
            .withPhase(Phase.COOLDOWN);
    }

    /**
     * Atomic binding transition. The episode, anchor, petition feedback and route accounting are
     * dropped in the same state write that enters quiet bound attendance, so no petition can
     * survive a binding and no half-cancelled episode is ever observable.
     */
    public LostSoulState bind() {
        return new LostSoulState(schemaVersion, LostSoulRules.phaseAfterBinding(), MobAnchor.none(),
            Episode.none(), EpisodeCadence.READY);
    }

    public LostSoulState unbind() {
        return new LostSoulState(schemaVersion, Phase.WANDER, MobAnchor.none(), Episode.none(),
            new EpisodeCadence(LostSoulRules.COOLDOWN_TICKS, 0, 0));
    }

    /**
     * Compact fixed-cardinality encoding. Representative populated states must encode below
     * {@link LostSoulRules#MAX_STATE_BYTES}.
     */
    public CompoundTag write() {
        final CompoundTag tag = new CompoundTag();
        tag.putInt("Version", schemaVersion);
        tag.putString("Phase", phase.name().toLowerCase(Locale.ROOT));
        anchor.position().ifPresent(position -> tag.putLong("AnchorPos", position.asLong()));
        anchor.dimension().ifPresent(dimension -> tag.putString("AnchorDim", dimension));
        tag.putInt("Episode", episode.remainingTicks());
        tag.putInt("Petition", episode.petitionRemainingTicks());
        tag.putInt("Settle", episode.settleRemainingTicks());
        tag.putInt("Pulse", episode.pulseRemainingTicks());
        tag.putInt("PulseCount", episode.pulsesEmitted());
        cadence.write(tag, "Cooldown");
        return tag;
    }

    /**
     * Reads version 1. A missing or unknown schema resets to a safe wander. Every remaining
     * duration is clamped without consulting elapsed world time, the petition pulse interval is
     * restored when it was persisted as zero so no feedback replays on load, and an anchor from
     * another dimension is dropped rather than chased.
     */
    public static LostSoulState read(final CompoundTag tag, final String currentDimension) {
        if (tag == null || tag.getIntOr("Version", 0) != SCHEMA_VERSION) {
            return empty();
        }
        final MobAnchor anchor = new MobAnchor(
            DataParsing.storedPosition(tag, "AnchorPos"),
            DataParsing.nonBlank(tag, "AnchorDim").filter(dimension -> dimension.equals(currentDimension))
        );
        final Episode episode = new Episode(
            tag.getIntOr("Episode", 0),
            tag.getIntOr("Petition", 0),
            tag.getIntOr("Settle", 0),
            LostSoulRules.resetPulseIntervalOnLoad(
                tag.getIntOr("Pulse", 0), LostSoulRules.PETITION_PULSE_INTERVAL_TICKS
            ),
            tag.getIntOr("PulseCount", 0)
        );
        final EpisodeCadence cadence = EpisodeCadence.read(tag, "Cooldown");
        final Phase stored = DataParsing.enumName(Phase.values(), tag.getStringOr("Phase", ""), Phase.WANDER);
        return new LostSoulState(
            SCHEMA_VERSION,
            stored == Phase.PETITION || stored == Phase.SETTLE ? Phase.APPROACH : stored,
            anchor,
            episode,
            cadence
        );
    }
}
