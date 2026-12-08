package tech.filmshift.filmshift.render

/**
 * Live before/after comparison for the preview. NONE renders normally;
 * VERTICAL splits left (original) / right (graded); HORIZONTAL splits
 * top (original) / bottom (graded). Fixed at the midpoint — not draggable.
 */
enum class SplitMode { NONE, VERTICAL, HORIZONTAL }
