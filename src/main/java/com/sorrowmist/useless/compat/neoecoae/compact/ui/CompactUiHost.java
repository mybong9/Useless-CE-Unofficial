package com.sorrowmist.useless.compat.neoecoae.compact.ui;

import cn.dancingsnow.neoecoae.blocks.entity.ECOMachineInterfaceBlockEntity;

/** The embedded interface at a compact controller's position. */
public interface CompactUiHost {
    ECOMachineInterfaceBlockEntity<?> compactInterfaceTarget();
}
