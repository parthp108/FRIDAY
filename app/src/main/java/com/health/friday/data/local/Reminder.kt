
package com.health.friday.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.health.friday.shared.protocol.Ids

@Entity(
    tableName = "reminders",
    indices = [Index(value = ["syncId"], unique = true)]
)
data class Reminder(

    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    val title: String,

    val timeMillis: Long,

    val enabled: Boolean = true,

    val repeatDaily: Boolean = false,

    @ColumnInfo(defaultValue = "''")
    val syncId: String = Ids.randomHex(16),

    val syncHlc: String? = null
)

