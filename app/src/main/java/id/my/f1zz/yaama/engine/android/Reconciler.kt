package id.my.f1zz.yaama.engine.android

import id.my.f1zz.yaama.domain.AppKey
import id.my.f1zz.yaama.domain.Gain
import id.my.f1zz.yaama.engine.api.*

/** Called only by the session worker. No proxy or PID is used as a durable key. */
class Reconciler(private val engine: AudioEngine) {
    private val sent = mutableMapOf<PlayerSession, Gain>()
    private var generation = 0L

    suspend fun reconcile(
        snapshot: PlaybackSnapshot.Available,
        targets: Map<AppKey, Gain>
    ): Map<PlayerSession, RequestResult> {
        if (snapshot.generation != engine.state.value.generation) return emptyMap()
        if (generation != snapshot.generation) {
            sent.clear()
            generation = snapshot.generation
        }
        val eligible = snapshot.players.filter { it.support == Support.ELIGIBLE }
        sent.keys.retainAll(eligible.toSet())
        val results = mutableMapOf<PlayerSession, RequestResult>()
        for (player in eligible) {
            val target = targets[player.owner] ?: continue
            if (sent[player] == target) {
                results[player] = RequestResult.SENT
                continue
            }
            val result = engine.applyGain(generation, player, target)
            if (result == RequestResult.SENT) sent[player] = target else sent.remove(player)
            results[player] = result
        }
        return results
    }
}
