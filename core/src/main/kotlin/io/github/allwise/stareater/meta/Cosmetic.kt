package io.github.allwise.stareater.meta

import io.github.allwise.stareater.sim.GameMode

/** The four things about the o that can be dressed up. One of each is worn at a time. */
enum class Slot(val title: String, val one: String) {
    COLOUR("COLOURS", "COLOUR"),
    TRAIL("TRAILS", "TRAIL"),
    HAT("HATS", "HAT"),
    SYMBOL("SYMBOLS", "SYMBOL"),
}

/**
 * Something you have to do rather than buy. [short] fits on a shop card (20 characters), [long] in
 * the panel beside it. [full] marks the ones that cannot be done in the demo.
 */
class Goal(val short: String, val long: String, val full: Boolean = false, val done: (Profile) -> Boolean)

private fun campaign(boss: Int) =
    Goal("CAMPAIGN LEVEL $boss", "Beat the boss on level $boss of the campaign.", full = boss > Profile.DEMO_LAST_LEVEL) { it.checkpoint >= boss }

private fun reach(mode: GameMode, name: String, level: Int, unit: String = "LEVEL") =
    Goal("$name $unit $level", "Reach ${unit.lowercase()} $level in ${mode.title}.", full = mode !in Profile.DEMO_MODES) { it.bestIn(mode) >= level }

/**
 * Everything in the skin shop. Looks only: nothing here may ever change how the game plays.
 *
 * The first of each [Slot] is the plain look, always owned: wearing it is how that slot is switched
 * off. The rest either have a [price] in stardust or a [goal] to reach, never both. How each one is
 * drawn is `gfx/PlayerArt`'s business.
 *
 * Saves hold these by constant name, so rename the title, not the constant.
 */
enum class Cosmetic(val slot: Slot, val title: String, val blurb: String, val price: Int = 0, val goal: Goal? = null) {
    CLASSIC(Slot.COLOUR, "CLASSIC", "Starlight white. Goes with everything."),
    ICE(Slot.COLOUR, "ICE", "Cool under pressure.", goal = campaign(10)),
    AMETHYST(Slot.COLOUR, "AMETHYST", "Twenty levels of pressure makes a gem.", goal = campaign(20)),
    SUPERNOVA(Slot.COLOUR, "SUPERNOVA", "Every colour at once. You earned it.", goal = campaign(30)),
    PHOSPHOR(Slot.COLOUR, "PHOSPHOR", "There is no spoon. There is an o.", goal = reach(GameMode.MATRIX, "MATRIX", 10)),
    ROSE(Slot.COLOUR, "ROSE", "Smells like stardust.", 150),
    MINT(Slot.COLOUR, "MINT", "Fresh. The letters will not notice.", 150),
    PEACH(Slot.COLOUR, "PEACH", "Soft, round and hard to catch.", 150),
    CHROME(Slot.COLOUR, "CHROME", "Polished till it shimmers.", 500),
    AURORA(Slot.COLOUR, "AURORA", "Northern lights, travel size.", 800),
    GILDED(Slot.COLOUR, "GILDED", "Subtle? No. Shiny? Very.", 1200),

    NO_TRAIL(Slot.TRAIL, "EXHAUST", "The plain old puff."),
    STARDUST(Slot.TRAIL, "GLITTER", "You will never get it out of the carpet.", 200),
    EMBERS(Slot.TRAIL, "EMBERS", "Running a bit hot.", 250),
    BUBBLES(Slot.TRAIL, "BUBBLES", "In space, no one can hear you pop.", 250),
    COMET(Slot.TRAIL, "COMET TAIL", "A long, cool streak of light.", 600),
    RAINBOW(Slot.TRAIL, "RAINBOW", "All the way across the sky.", 1000),
    SLIPSTREAM(Slot.TRAIL, "SLIPSTREAM", "Go with it.", goal = reach(GameMode.FLOW, "FLOW", 10)),

    NO_HAT(Slot.HAT, "NO HAT", "Bare and aerodynamic."),
    PARTY_HAT(Slot.HAT, "PARTY HAT", "Every star is a celebration.", 120),
    NISSE(Slot.HAT, "NISSE HAT", "Good all year round. Leave out porridge.", 150),
    ANTENNAE(Slot.HAT, "ANTENNAE", "Reception is excellent up here.", 200),
    TOP_HAT(Slot.HAT, "TOP HAT", "Being eaten is no excuse to look shabby.", 350),
    VIKING(Slot.HAT, "VIKING HELMET", "Not historically accurate. Very fierce.", 450),
    CROWN(Slot.HAT, "CROWN", "It does nothing. It costs a fortune.", 2000),
    HALO(Slot.HAT, "HALO", "For patience beyond the call.", goal = reach(GameMode.ENDLESS, "ENDLESS", 10, "WAVE")),
    PROPELLER(Slot.HAT, "PROPELLER CAP", "For showing up.", goal = Goal("7 DAILY RUN DAYS", "Score in the daily run on seven different days.") { it.dailyHistory().size >= 7 }),
    GRADUATE(Slot.HAT, "MORTARBOARD", "Doctor of Eating Things.", goal = Goal("FULL SKILL TREE", "Buy every skill in the skill tree.", full = true) { it.mastered }),

    THE_O(Slot.SYMBOL, "THE o", "The original."),
    SQUARE(Slot.SYMBOL, "SQUARE", "An o with corners. Cuts them, too.", 200),
    QUESTION(Slot.SYMBOL, "WHAT?", "Even you are not sure.", 250),
    ROGUE(Slot.SYMBOL, "ROGUE @", "Older players will nod at you.", 300),
    SMILEY(Slot.SYMBOL, "SMILEY", "Looks where it is going. Do you?", 400),
    HEART(Slot.SYMBOL, "HEART", "The letters love you. With ketchup.", 500),
    SATURN(Slot.SYMBOL, "SATURN", "You liked it, so you put a ring on it.", 800);

    /** The plain look of its slot: owned from the start, worn when nothing else is. */
    val plain: Boolean get() = price == 0 && goal == null

    companion object {
        fun of(slot: Slot): List<Cosmetic> = values().filter { it.slot == slot }
        fun plain(slot: Slot): Cosmetic = values().first { it.slot == slot }
    }
}

/** What the o is wearing: one [Cosmetic] a slot. */
class Look(private val worn: Map<Slot, Cosmetic> = emptyMap()) {
    operator fun get(slot: Slot): Cosmetic = worn[slot] ?: Cosmetic.plain(slot)

    /** The same, with [c] on instead of whatever was in its slot. */
    fun with(c: Cosmetic): Look = Look(worn + (c.slot to c))
}
