package app.zapitch.tv.ui.shell

import app.zapitch.tv.R

/** Where someone can go. Each has one job. */
enum class Place(
    val label: Int,
    val icon: Int,
) {
    Search(R.string.search, R.drawable.ic_search),
    Home(R.string.home, R.drawable.ic_home),
    LiveTv(R.string.section_live, R.drawable.ic_live),
    Guide(R.string.guide, R.drawable.ic_guide),
    Sports(R.string.section_sports, R.drawable.ic_sports),
    Movies(R.string.movies, R.drawable.ic_movies),
    Shows(R.string.shows, R.drawable.ic_shows),
    Library(R.string.library, R.drawable.ic_library),
    Settings(R.string.settings, R.drawable.ic_settings),
}
