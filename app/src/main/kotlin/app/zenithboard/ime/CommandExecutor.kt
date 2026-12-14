package app.zenithboard.ime

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import app.zenithboard.core.command.KeyboardCommand
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Runs Command Palette commands against the live field and the device.
 *
 * Date and time are typed straight into the field; clipboard actions go through the
 * editor's context-menu actions, which every editor that accepts a keyboard implements;
 * app launching is a plain launch intent. Everything runs locally — no command reaches
 * the network, and nothing here reads the clipboard itself.
 */
class CommandExecutor(
    private val editor: TextEditor,
    private val context: Context,
    private val hooks: Hooks,
) {
    /** The two commands that belong to the keyboard itself. */
    interface Hooks {
        fun openTranslation()
        fun toggleVoice()
    }

    /** @return false when the device cannot honour the command (the palette stays open). */
    fun run(
        command: KeyboardCommand,
        argument: String,
    ): Boolean =
        when (command.id) {
            "date" -> commitStamp("yyyy-MM-dd")
            "time" -> commitStamp("HH:mm")
            "copy" -> copySelection()
            "paste" -> pasteClipboard()
            "selectall" -> editor.contextMenuAction(android.R.id.selectAll)
            "translate" -> {
                hooks.openTranslation()
                true
            }

            "voice" -> {
                hooks.toggleVoice()
                true
            }

            "screenshot" -> editor.sendKey(android.view.KeyEvent.KEYCODE_SYSRQ, 0)
            "open" -> launchApp(argument)
            else -> false
        }

    /** The field's selection, if any, onto the system clipboard. */
    private fun copySelection(): Boolean {
        val selection = editor.selectedText() ?: return false
        clipboard().setPrimaryClip(ClipData.newPlainText("zenithboard", selection))
        return true
    }

    /** The system clipboard's text into the field, like the context menu's paste. */
    private fun pasteClipboard(): Boolean {
        val text = clipboard().primaryClip?.getItemAt(0)?.text?.toString() ?: return false
        editor.commit(text)
        return true
    }

    private fun clipboard(): ClipboardManager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager

    private fun commitStamp(pattern: String): Boolean {
        editor.commit(SimpleDateFormat(pattern, Locale.getDefault()).format(Date()))
        return true
    }

    private fun launchApp(packageName: String): Boolean {
        val id = packageName.trim()
        if (id.isEmpty()) return false
        val intent = context.packageManager.getLaunchIntentForPackage(id) ?: return false
        return runCatching {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        }.getOrDefault(false)
    }
}
