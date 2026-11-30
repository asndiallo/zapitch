package app.zapitch.tv.ui.sports

import app.zapitch.domain.model.FixtureWindow
import app.zapitch.domain.model.Sport
import app.zapitch.tv.R

internal val Sport.label: Int
    get() =
        when (this) {
            Sport.Soccer -> R.string.sport_soccer
            Sport.Basketball -> R.string.sport_basketball
            Sport.AmericanFootball -> R.string.sport_american_football
            Sport.Hockey -> R.string.sport_hockey
            Sport.Baseball -> R.string.sport_baseball
            Sport.Tennis -> R.string.sport_tennis
            Sport.Fighting -> R.string.sport_fighting
            Sport.Motorsport -> R.string.sport_motorsport
            Sport.Golf -> R.string.sport_golf
            Sport.Rugby -> R.string.sport_rugby
            Sport.Cricket -> R.string.sport_cricket
            Sport.Other -> R.string.sport_other
        }

internal val FixtureWindow.label: Int
    get() =
        when (this) {
            FixtureWindow.LiveNow -> R.string.live_now
            FixtureWindow.Today -> R.string.today
            FixtureWindow.Upcoming -> R.string.upcoming
        }
