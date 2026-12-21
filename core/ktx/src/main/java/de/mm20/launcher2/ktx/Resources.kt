package de.mm20.launcher2.ktx

import android.content.res.Resources
import android.content.res.TypedArray
import android.graphics.drawable.Drawable
import androidx.core.content.res.ResourcesCompat

fun Resources.getIntArrayOrNull(id: Int): IntArray? {
    return try {
        getIntArray(id)
    } catch (e: Resources.NotFoundException) {
        null
    }
}

fun Resources.getDrawableOrNull(id: Int, theme: Resources.Theme? = null): Drawable? {
    return try {
        ResourcesCompat.getDrawable(this, id, theme)
    } catch (e: Resources.NotFoundException) {
        null
    }
}

fun Resources.obtainTypedArrayOrNull(id: Int): TypedArray? {
    return try {
        obtainTypedArray(id)
    } catch (e: Resources.NotFoundException) {
        null
    }
}