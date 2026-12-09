package net.officineitalia.app.ui.common

import androidx.core.content.ContextCompat
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import net.officineitalia.app.R

/**
 * SwipeRefreshLayout: colori dell'indicatore coerenti con la marca.
 * Gli attributi `progressTint`/`progressBackgroundColorSchemeColor` non
 * esistono in XML, quindi si impostano qui una volta per tutte.
 */
fun SwipeRefreshLayout.vestiDaOfficineItalia() {
    setColorSchemeColors(ContextCompat.getColor(context, R.color.red_500))
    setProgressBackgroundColorSchemeColor(ContextCompat.getColor(context, R.color.carbon_750))
}
