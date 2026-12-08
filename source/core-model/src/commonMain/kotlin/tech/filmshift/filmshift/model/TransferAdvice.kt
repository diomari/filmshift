package tech.filmshift.filmshift.model

/**
 * project.md §3 and §7.3. The target user's most common failure is applying a
 * creative LUT to log footage, or a conversion LUT to already-converted footage.
 *
 * These WARN. They never block — the user may know something we don't, and a
 * heuristic that refuses work is worse than one that mentions a doubt.
 */
object TransferAdvice {

    fun check(clipTransfer: InputTransfer, lutIsLogConversion: Boolean): String? = when {
        // Never guess out loud. An unclassified clip is common (most 8-bit AVC
        // phone footage carries no transfer tag at all), and warning on a guess
        // trains the user to dismiss every banner.
        clipTransfer == InputTransfer.UNKNOWN -> null

        clipTransfer.isLog && !lutIsLogConversion ->
            "This clip looks like log footage, but this LUT isn't a log conversion. " +
                "The result may look washed out. Convert to Rec.709 first, or carry on if " +
                "that's the look you want."

        !clipTransfer.isLog && lutIsLogConversion ->
            "This footage is already Rec.709, but this LUT looks like a log conversion. " +
                "Applying it will likely crush contrast."

        else -> null
    }
}
