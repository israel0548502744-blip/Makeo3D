package com.triposr.mobile

sealed interface Screen {
    data object Home : Screen
    data object Create : Screen
    data object Processing : Screen
    data object Result : Screen
    data object Projects : Screen
    data object Diagnostics : Screen
    data object Extra : Screen
    data object Models : Screen
    data object Legal : Screen
    /** Everything that can be made, in groups. */
    data object Make : Screen
    /** Settings and everything around them. */
    data object More : Screen
    /** Drawing and sculpting from a plain shape. */
    data object Sculpt : Screen
    /** A chess set from saved models. */
    data object Chess : Screen
    /** The same photo made by both models, side by side. */
    data object Compare : Screen
}
