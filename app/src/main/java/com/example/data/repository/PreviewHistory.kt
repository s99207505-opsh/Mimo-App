package com.example.data.repository

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.example.data.model.AssistantMode
import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.google.firebase.Timestamp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Date
import java.util.UUID

/** Guest history only. No credentials, source files or images are stored here. */
internal class PreviewHistory(context: Context) : ChatStore by InMemoryPreviewChatStore() {
    private val path = File(context.noBackupFilesDir, "preview-history.db")
    private val revisions = MutableStateFlow(0L)
    private val db by lazy {
        SQLiteDatabase.openOrCreateDatabase(path, null).apply {
            setForeignKeyConstraintsEnabled(true)
            execSQL("""CREATE TABLE IF NOT EXISTS chats(
                id TEXT PRIMARY KEY, title TEXT, mode TEXT, pinned INTEGER DEFAULT 0, updated INTEGER)""")
            execSQL("""CREATE TABLE IF NOT EXISTS messages(
                id TEXT PRIMARY KEY, chat TEXT REFERENCES chats(id) ON DELETE CASCADE,
                role TEXT, body TEXT, seq INTEGER, attachment INTEGER, note TEXT, created INTEGER)""")
            execSQL("CREATE INDEX IF NOT EXISTS by_chat ON messages(chat,seq)")
        }
    }

    override fun observeConversations(userId: String) = revisions.map {
        db.rawQuery("""SELECT id,title,mode,pinned,updated,
            (SELECT count(*) FROM messages WHERE chat=chats.id),
            (SELECT substr(body,1,200) FROM messages WHERE chat=chats.id ORDER BY seq DESC LIMIT 1)
            FROM chats ORDER BY pinned DESC,updated DESC""",null).use { c ->
            buildList {
                while (c.moveToNext()) add(Conversation(id=c.getString(0),userId=userId,title=c.getString(1),
                    assistantMode=c.getString(2),pinned=c.getInt(3)!=0,updatedAt=Timestamp(Date(c.getLong(4))),
                    messageCount=c.getLong(5),preview=c.getString(6).orEmpty()))
            }
        }
    }.flowOn(Dispatchers.IO)

    override fun observeMessages(userId: String, conversationId: String) = revisions.map {
        db.rawQuery("SELECT id,role,body,seq,attachment,note,created FROM messages WHERE chat=? ORDER BY seq",
            arrayOf(conversationId)).use { c ->
            buildList {
                while (c.moveToNext()) add(ChatMessage(id=c.getString(0),userId=userId,conversationId=conversationId,
                    role=c.getString(1),text=c.getString(2),sequence=c.getLong(3),hasAttachment=c.getInt(4)!=0,
                    attachmentNote=c.getString(5),createdAt=Timestamp(Date(c.getLong(6)))))
            }
        }
    }.flowOn(Dispatchers.IO)

    private suspend fun <T> write(block: SQLiteDatabase.() -> T): Result<T> = withContext(Dispatchers.IO) {
        try {
            db.beginTransaction()
            val result = try { db.block().also { db.setTransactionSuccessful() } } finally { db.endTransaction() }
            revisions.update { it + 1 }
            Result.success(result)
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) { Result.failure(e) }
    }

    private fun SQLiteDatabase.insertTurn(chat: String, role: String, body: String, seq: Long,
        attachment: Boolean, note: String?): String {
        val id = UUID.randomUUID().toString()
        execSQL("INSERT INTO messages VALUES (?,?,?,?,?,?,?,?)",
            arrayOf<Any?>(id,chat,role,body.take(32000),seq,if (attachment) 1 else 0,note,System.currentTimeMillis()))
        return id
    }

    override suspend fun createConversationWithFirstMessage(userId: String,title: String,assistantMode: AssistantMode,
        firstUserText: String,hasAttachment: Boolean,attachmentNote: String?) = write {
        val id = UUID.randomUUID().toString()
        execSQL("INSERT INTO chats(id,title,mode,updated) VALUES(?,?,?,?)",
            arrayOf<Any?>(id,title,assistantMode.firestoreValue,System.currentTimeMillis()))
        insertTurn(id,"user",firstUserText,1,hasAttachment,attachmentNote)
        id
    }

    override suspend fun addMessageAndUpdateConversation(userId: String,conversationId: String,role: String,text: String,
        hasAttachment: Boolean,attachmentNote: String?,sequence: Long,updatedTitle: String?) = write {
        execSQL("UPDATE chats SET updated=?,title=coalesce(?,title) WHERE id=?",
            arrayOf<Any?>(System.currentTimeMillis(),updatedTitle,conversationId))
        insertTurn(conversationId,role,text,sequence,hasAttachment,attachmentNote)
    }
    override suspend fun updateMessageText(userId: String,conversationId: String,messageId: String,newText: String) =
        write { execSQL("UPDATE messages SET body=? WHERE id=? AND chat=?",arrayOf(newText.take(32000),messageId,conversationId)) }
    override suspend fun renameConversation(userId: String,conversationId: String,newTitle: String) =
        write { execSQL("UPDATE chats SET title=? WHERE id=?",arrayOf(newTitle,conversationId)) }
    override suspend fun togglePinConversation(userId: String,conversationId: String,pinned: Boolean) =
        write { execSQL("UPDATE chats SET pinned=? WHERE id=?",arrayOf<Any?>(if (pinned) 1 else 0,conversationId)) }
    override suspend fun updateConversationMode(userId: String,conversationId: String,mode: AssistantMode) =
        write { execSQL("UPDATE chats SET mode=? WHERE id=?",arrayOf(mode.firestoreValue,conversationId)) }
    override suspend fun deleteConversation(userId: String,conversationId: String) =
        write { execSQL("DELETE FROM chats WHERE id=?",arrayOf(conversationId)) }
}
