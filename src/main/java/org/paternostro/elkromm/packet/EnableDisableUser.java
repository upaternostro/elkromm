package org.paternostro.elkromm.packet;

import org.paternostro.elkromm.ElkronCommand;

/**
 * Copyright Ugo Paternostro 2017-2026. Licensed under the EUPL-1.2 or later.
 */
public class EnableDisableUser extends ElkrommPacket {
    public EnableDisableUser(int plantCode12, int plantCode34, int totalPackets, int index, int dataLength, byte[] data) {
        super(Direction.FROM_CLIENT, plantCode12, plantCode34, 0, 0, dataLength, ElkronCommand.ENABLE_DISABLE_USER.getValue(), data);

        if (totalPackets != 0) throw new IllegalArgumentException("EnableDisableUser: totalPackets: expected 0, found " + totalPackets);
        if (index != 0) throw new IllegalArgumentException("EnableDisableUser: index: expected 0, found " + index);
        if (dataLength != 2) throw new IllegalArgumentException("EnableDisableUser: dataLength: expected 2, found " + dataLength);
        if (!(dataLength == 2 && data != null && data.length == 2)) throw new IllegalArgumentException("EnableDisableUser: data: mismatch in data length");
    }
}
