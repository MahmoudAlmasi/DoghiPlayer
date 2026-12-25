package com.doghiplayer.ui.browse

import com.doghiplayer.data.AddedChoice
import com.doghiplayer.data.AddedChats
import com.doghiplayer.i18n.Strings
import com.doghiplayer.ui.components.MenuAction
import com.doghiplayer.ui.icons.DoghiIcons

/**
 * The chat menu's last entry on the phone, the tablet and the television (HX86).
 *
 * "Remove from DoghiPlayer" unticks the chat in the viewer's own picks. While the "All chats" switch is
 * on there is no pick to untick, and the viewer chose strictly every chat or their own picks, so a
 * chat is never carved out of "all": the entry says so and offers the switch ("Turn off All chats")
 * in Remove's place. Turning it off brings the kept picks back, and Remove returns with them.
 */
fun chatRemoveAction(
    s: Strings,
    choice: AddedChoice,
    onRemove: () -> Unit,
    onTurnOffAllChats: () -> Unit,
): MenuAction =
    if (AddedChats.removable(choice)) {
        MenuAction(
            label = s.browseRemoveChat,
            icon = DoghiIcons.VisibilityOff,
            detail = s.browseRemoveChatDetailChosen,
            onSelect = onRemove,
        )
    } else {
        MenuAction(
            label = s.browseTurnOffAllChats,
            icon = DoghiIcons.VisibilityOff,
            detail = s.browseTurnOffAllChatsDetail,
            onSelect = onTurnOffAllChats,
        )
    }
