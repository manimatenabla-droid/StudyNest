package com.studynest.app
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.*
import androidx.compose.material3.Text
import com.studynest.app.data.*
import com.studynest.app.ui.*
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
  override fun onCreate(s: Bundle?) { super.onCreate(s)
    val dao = Db.get(this).dao()
    setContent { NestTheme(isSystemInDarkTheme()) {
      val scope = rememberCoroutineScope()
      var open by remember { mutableStateOf<Folder?>(null) }
      val folders by dao.folders(null).collectAsState(emptyList())
      val doubts by dao.openDoubts().collectAsState(emptyList())
      val f = open
      if (f == null) Home(dao, folders, doubts.size, { open = it }, {}, {},
        { scope.launch { dao.put(Folder(name = "New folder")) } }, { /* TODO: Note/Doubt/Scan/Import actions */ })
      else { val blocks by dao.blocks(f.id).collectAsState(emptyList())
        Editor(blocks, { b -> scope.launch { dao.put(b) } }, { t -> scope.launch { dao.put(Block(folderId = f.id, type = t, position = blocks.size)) } }, {}) } } }
  }
}
