package app.zapitch.domain.catalog

/**
 * What a title or a category is about, read from a provider's words in the languages lists commonly use: "Action &
 * Adventure", "HORREUR/EPOUVANTE" and "Krimi" all say something. A set of bits, since a list has thousands of genres to
 * compare.
 */
public class Themes private constructor(
    private val bits: Int,
) {
    public val isEmpty: Boolean get() = bits == 0

    public operator fun plus(other: Themes): Themes = Themes(bits or other.bits)

    override fun equals(other: Any?): Boolean = other is Themes && other.bits == bits

    override fun hashCode(): Int = bits

    /** Whether everything in [other] is here too. */
    public operator fun contains(other: Themes): Boolean = bits and other.bits == other.bits

    /** From 0, nothing in common, to 1, the same. */
    public fun overlap(other: Themes): Float {
        val shared = weight(bits and other.bits)
        return if (shared == 0f) 0f else shared * shared / (weight(bits) * weight(other.bits))
    }

    private enum class Theme(
        words: String,
        /** Nearly everything is a drama, so sharing that says little. */
        val weight: Float = 1f,
    ) {
        Action("action accion azione aktion acao aksiyon اكشن"),
        Adventure("adventure aventure aventura avventura abenteuer macera مغامرات"),
        Comedy("comedy comedie comedia commedia komodie komedi كوميدي كوميديا"),
        Drama("drama drame drammatico dram دراما", weight = 0.3f),
        Romance("romance romantic romantique romantico romatico romantik liebesfilm رومانسي رومانسية"),
        Horror("horror horreur terror epouvante korku رعب"),
        Thriller("thriller suspense suspenso gerilim"),
        Crime("crime crimen policier krimi gangster gangsters mafia suc جريمة"),
        Mystery("mystery mystere misterio mistero gizem غموض"),
        ScienceFiction("sci scifi sf fiction ficcion ficcao fantascienza kurgu"),
        Fantasy("fantasy fantastique fantasia fantastico fantasty fantastik فانتازيا"),
        War("war guerre belico guerra krieg kriegsfilm savas حرب"),
        Western("western westerns"),
        Documentary(
            "documentary documentaries documentaire documentaires documentales documental documentario dokumentation " +
                "dokumentarfilm belgesel وثائقي وثائقية",
        ),
        Animation("animation animacion animazione animacao anime manga cartoon cartoons zeichentrick animasyon"),
        Family("family famille familia famiglia familie kids children jeunesse kinder ninos figli aile اطفال"),
        Music("music musical musicals concerts musique musica musik"),
        Superheroes("marvel dc superhero superheroes"),
        Christmas("christmas noel weihnachts weihnachten navidad"),
        History("history histoire historia storia geschichte tarih historical"),
        Reality("reality realite"),
        ;

        val words = words.split(' ')
    }

    public companion object {
        public val None: Themes = Themes(0)

        private val byWord: Map<String, Int> =
            Theme.entries.flatMap { theme -> theme.words.map { it to (1 shl theme.ordinal) } }.toMap()

        public fun of(text: String): Themes {
            val folded = FoldedText.of(text)
            var bits = 0
            var start = -1
            for (index in 0..folded.length) {
                val inWord = index < folded.length && folded[index].isLetter()
                if (inWord && start < 0) start = index
                if (!inWord && start >= 0) {
                    bits = bits or (byWord[folded.substring(start, index)] ?: 0)
                    start = -1
                }
            }
            return Themes(bits)
        }

        private fun weight(bits: Int): Float {
            var sum = 0f
            for (theme in Theme.entries) if (bits and (1 shl theme.ordinal) != 0) sum += theme.weight
            return sum
        }
    }
}
