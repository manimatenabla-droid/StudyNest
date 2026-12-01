package com.studynest.app.data
import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow
import java.util.UUID

@Entity data class Folder(@PrimaryKey val id: String = UUID.randomUUID().toString(), val parentId: String? = null,
  val name: String, val color: Long = 0xFF6C63FF, val createdAt: Long = System.currentTimeMillis())

// type: TEXT, CHECK, IMAGE, FILE, DOUBT. For DOUBT, checked = solved. index holds extracted PDF/Office text for search.
@Entity data class Block(@PrimaryKey val id: String = UUID.randomUUID().toString(), val folderId: String,
  val type: String = "TEXT", val text: String = "", val uri: String? = null, val checked: Boolean = false,
  val index: String = "", val position: Int = 0)

@Dao interface NoteDao {
  @Query("SELECT * FROM Folder WHERE parentId IS :parent ORDER BY createdAt") fun folders(parent: String?): Flow<List<Folder>>
  @Query("SELECT * FROM Folder WHERE id = :id") suspend fun folder(id: String): Folder?
  @Query("SELECT * FROM Block WHERE folderId = :f ORDER BY position") fun blocks(f: String): Flow<List<Block>>
  @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM Block WHERE folderId = :f") suspend fun nextPos(f: String): Int
  @Query("SELECT * FROM Block WHERE text LIKE '%'||:q||'%' OR `index` LIKE '%'||:q||'%' LIMIT 50") fun search(q: String): Flow<List<Block>>
  @Query("SELECT * FROM Block WHERE type='DOUBT' AND checked=0") fun openDoubts(): Flow<List<Block>>
  @Query("SELECT COUNT(*) FROM Block WHERE folderId=:f") fun count(f: String): Flow<Int>
  @Query("SELECT COUNT(*) FROM Block WHERE folderId=:f AND type='DOUBT' AND checked=0") fun openDoubtCount(f: String): Flow<Int>
  @Query("SELECT COUNT(*) FROM Block") fun totalBlocks(): Flow<Int>
  @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun put(f: Folder)
  @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun put(b: Block)
  @Delete suspend fun del(b: Block)
  @Query("SELECT * FROM Folder") suspend fun allFolders(): List<Folder>
  @Query("SELECT * FROM Block") suspend fun allBlocks(): List<Block>
}
@Database(entities = [Folder::class, Block::class], version = 1, exportSchema = false)
abstract class Db : RoomDatabase() { abstract fun dao(): NoteDao
  companion object { fun get(c: Context) = Room.databaseBuilder(c, Db::class.java, "nest.db").build() } }
