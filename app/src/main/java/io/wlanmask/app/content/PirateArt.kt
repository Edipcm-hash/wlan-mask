package io.wlanmask.app.content

/**
 * Deterministic ASCII art for the easter egg: two crossed pirate swords behind a
 * patched pirate head, with "STAY SAFE" underneath.
 * Pure content, snapshot-tested. The head is layered in front of the sword crossing.
 */
object PirateArt {

    /**
     * 18 rows: blades enter from the top corners, cross at the guard line, and the
     * patched head sits in front of the crossing so it reads as "behind the head".
     */
    val SCENE: List<String> = buildList {
        add("        \\        /        ")
        add("         \\      /         ")
        add("          \\    /          ")
        add("           \\  /           ")
        add("     =======\\/=======     ")
        add("     .------/\\------.     ")
        add("    /  ~ BANDANA ~   \\    ")
        add("   |   .---------.    |   ")
        add("   |  /           \\   |   ")
        add("   | |   (x) (o)   |  |   ")
        add("   | |     /\\      |  |   ")
        add("   |  \\   \\__/    /   |   ")
        add("    \\  '---------'    /   ")
        add("     '-.___________.-'    ")
        add("        /|     |\\         ")
        add("       / |     | \\        ")
        add("      /  |_____|  \\       ")
        add("     /   |     |   \\      ")
    }

    /** The pure head only (kept for the settings preview). */
    val PIRATE_HEAD: List<String> = SCENE.drop(4)

    val STAY_SAFE: List<String> = buildList {
        add("   ____  _____  __  __   ____    _    _____ _____ ")
        add("  / ___||_   _| \\ \\/ /  / ___|  / \\  |  ___|  ___|")
        add("  \\___ \\  | |    \\  /   \\___ \\ / _ \\ | |_  | |_   ")
        add("   ___) | | |    /  \\    ___) / ___ \\|  _| |  _|  ")
        add("  |____/  |_|   /_/\\_\\  |____/_/   \\_\\_|   |_|    ")
    }

    /** Full frame: scene, blank line, ASCII slogan. */
    fun fullFrame(): String = buildString {
        SCENE.forEach { appendLine(it) }
        appendLine()
        STAY_SAFE.forEach { appendLine(it) }
    }.trimEnd()

    fun frameWidth(): Int = (SCENE + STAY_SAFE).maxOfOrNull { it.length } ?: 0

    fun frameHeight(): Int = SCENE.size + STAY_SAFE.size + 1
}
