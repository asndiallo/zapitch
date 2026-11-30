package app.zapitch.domain.usecase

import app.zapitch.domain.model.Fixture
import app.zapitch.domain.port.EventReader
import app.zapitch.domain.sports.FixtureBuilder
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

public class ObserveFixtures(
    private val events: EventReader,
    private val computeDispatcher: CoroutineDispatcher,
) {
    public operator fun invoke(): Flow<List<Fixture>> =
        events.broadcasts().map(FixtureBuilder::build).flowOn(computeDispatcher)
}
