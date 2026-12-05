package br.com.capixalma.core.data

import br.com.capixalma.core.data.db.LearningDao
import br.com.capixalma.core.domain.prediction.LearnedSequence
import br.com.capixalma.core.domain.prediction.LearningRepository
import br.com.capixalma.core.domain.prediction.SequenceKey

internal class RoomLearningRepository(private val dao: LearningDao) : LearningRepository {
    override suspend fun load(): List<LearnedSequence> =
        dao.all().map { LearnedSequence(SequenceKey(it.context, it.next), it.count, it.lastUsed) }

    override suspend fun record(sequences: List<SequenceKey>, nowMillis: Long) {
        dao.record(sequences.map { it.context to it.next }, nowMillis)
    }

    override suspend fun clear() {
        dao.clear()
    }
}
