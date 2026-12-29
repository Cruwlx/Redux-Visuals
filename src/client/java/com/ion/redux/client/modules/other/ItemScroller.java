package com.ion.redux.client.modules.other;

import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.BooleanSetting;

public final class ItemScroller extends Module {
    public final BooleanSetting reverse = addSetting(new BooleanSetting("Обратная прокрутка", false));

    public ItemScroller() {
        super("ItemScroller", "Колесо над слотом переносит по одному предмету между инвентарями", Category.PLAYER);
    }
}
