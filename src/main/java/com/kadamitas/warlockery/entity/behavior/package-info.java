/**
 * Shared mob scheduling, bounded searches, combat and ambient activities.
 * Absolute game-time deadlines advance while unloaded. Remaining-tick counters
 * advance only on loaded ticks. Preserve this distinction in saved mob state.
 */
package com.kadamitas.warlockery.entity.behavior;
