package app.zapitch.domain.port

import app.zapitch.domain.model.CategoryGroup
import kotlinx.coroutines.flow.Flow

/** Which countries and themes one profile wants to see. */
public interface GroupSelection {
    public fun groups(): Flow<List<CategoryGroup>>

    public suspend fun setSelected(
        group: CategoryGroup,
        selected: Boolean,
    )

    public suspend fun clearSelection()
}
