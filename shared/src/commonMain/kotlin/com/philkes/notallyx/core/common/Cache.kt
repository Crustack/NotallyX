package com.philkes.notallyx.core.common

import com.philkes.notallyx.data.model.BaseNote
import kotlin.concurrent.Volatile

object Cache {

    var list: List<BaseNote> = ArrayList()

    @Volatile private var pendingNote: BaseNote? = null

    fun putPending(note: BaseNote) {
        pendingNote = note
    }

    fun consumePending(id: Long): BaseNote? {
        val note = pendingNote
        return if (note != null && note.id == id) {
            pendingNote = null
            note
        } else {
            list.find { it.id == id }
        }
    }

    fun clearPending(id: Long? = null) {
        if (id == null || pendingNote?.id == id) {
            pendingNote = null
        }
    }
}
