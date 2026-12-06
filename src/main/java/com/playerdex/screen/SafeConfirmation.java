package com.playerdex.screen;

import it.unimi.dsi.fastutil.booleans.BooleanConsumer;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.network.chat.Component;

final class SafeConfirmation extends ConfirmScreen {
    private static final Component CANCEL = Component.translatable("gui.cancel");

    SafeConfirmation(BooleanConsumer action, Component title, Component message, Component confirm) {
        super(action, title, message, confirm, CANCEL);
    }

    @Override protected void setInitialFocus() {
        // Give Enter the same safe default as Escape until the user chooses Delete.
        for (var child : children()) if (child instanceof Button button && CANCEL.equals(button.getMessage())) {
            setInitialFocus(button);
            return;
        }
        super.setInitialFocus();
    }
}
