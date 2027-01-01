package com.mg4.arcade

/** Looks only: every tank drives, aims and takes hits the same way. */
enum class Style(val label: String) { CLASSIC("Classic"), HEAVY("Heavy"), SCOUT("Scout"), TWIN("Twin"), MONSTER("Monster"), HOVER("Hover") }
enum class Pattern(val label: String) { PLAIN("Plain"), STRIPES("Stripes"), CHECKS("Checks"), CAMO("Camo"), STAR("Star") }
enum class Trail(val label: String) { DOTS("Dots"), SMOKE("Smoke"), RAINBOW("Rainbow"), STARS("Stars") }

enum class Colour(val label: String, val rgb: Int) {
    BLUE("Blue", 0xFF3D9BFF.toInt()), ORANGE("Orange", 0xFFFF9A3D.toInt()), RED("Red", 0xFFFF5757.toInt()),
    GREEN("Green", 0xFF43D675.toInt()), PURPLE("Purple", 0xFFB07CFF.toInt()), PINK("Pink", 0xFFFF7AC8.toInt()),
    YELLOW("Yellow", 0xFFFFE04D.toInt()), TEAL("Teal", 0xFF35D6D0.toInt()), WHITE("White", 0xFFEDF1F7.toInt()),
    GREY("Grey", 0xFF93A0B8.toInt()),
}

class Look(val style: Style, val rgb: Int, val pattern: Pattern = Pattern.PLAIN)

/** One member of the family and how they like their tank. */
class Profile(val id: Int, var name: String, var colour: Colour) {
    var style = Style.CLASSIC
    var pattern = Pattern.PLAIN
    var trail = Trail.SMOKE
    /** Shows more of the shot's path. A head start for younger players. */
    var longAim = false
    /** Tanks matches, not rounds. */
    var played = 0
    var wins = 0
    val look get() = Look(style, colour.rgb, pattern)

    fun encode() = listOf(id, name, colour, style, pattern, trail, longAim, played, wins).joinToString("\t")

    companion object {
        fun decode(s: String): Profile? = runCatching {
            val p = s.split('\t')
            Profile(p[0].toInt(), cleanName(p[1], "Player"), Colour.valueOf(p[2])).apply {
                style = Style.valueOf(p[3]); pattern = Pattern.valueOf(p[4]); trail = Trail.valueOf(p[5])
                longAim = p[6].toBoolean(); played = p[7].toInt(); wins = p[8].toInt()
            }
        }.getOrNull()
    }
}

/** Everyone's profiles, and who is sitting where. Seat 0 is the driver's side, on the right. No Android code. */
class Family private constructor(private val list: MutableList<Profile>, private val seats: IntArray) {
    val people: List<Profile> get() = list

    fun find(id: Int) = list.firstOrNull { it.id == id }
    fun at(seat: Int): Profile = find(seats[seat])!!

    /** Seats someone. If they're already in the other seat, the two people swap. */
    fun seat(seat: Int, id: Int) {
        if (find(id) == null) return
        if (seats[1 - seat] == id) seats[1 - seat] = seats[seat]
        seats[seat] = id
    }

    /** A new profile in a colour nobody has yet, or null if the family is full. */
    fun add(): Profile? {
        if (list.size >= MAX) return null
        val id = list.maxOf { it.id } + 1
        val number = (1..MAX).first { n -> list.none { it.name == "Player $n" } }
        val colour = Colour.values().first { c -> list.none { it.colour == c } }
        return Profile(id, "Player $number", colour).also { it.style = Style.values()[id % Style.values().size]; list.add(it) }
    }

    val canRemove get() = list.size > 2

    fun remove(id: Int) {
        if (!canRemove) return
        list.removeAll { it.id == id }
        for (s in 0..1) if (seats[s] == id) seats[s] = list.first { it.id != seats[1 - s] }.id
    }

    /** Counts a finished Tanks match. The car keeps no score. */
    fun record(winner: Int, level: Level) {
        for (s in 0..if (level == Level.HUMAN) 1 else 0) at(s).apply { played++; if (winner == s) wins++ }
    }

    fun encode() = (listOf(seats.joinToString(",")) + list.map { it.encode() }).joinToString("\n")

    companion object {
        const val MAX = 8

        fun fresh(names: List<String>) = Family(
            mutableListOf(Profile(1, names[0], Colour.BLUE), Profile(2, names[1], Colour.ORANGE)), intArrayOf(1, 2),
        )

        fun decode(s: String): Family? = runCatching {
            val lines = s.split('\n')
            val list = lines.drop(1).mapNotNull(Profile::decode).distinctBy { it.id }.take(MAX).toMutableList()
            require(list.size >= 2)
            val seats = ints(lines[0]).filter { id -> list.any { it.id == id } }.distinct().toMutableList()
            for (p in list) if (seats.size < 2 && p.id !in seats) seats.add(p.id)
            Family(list, seats.take(2).toIntArray())
        }.getOrNull()
    }
}
