package org.paternostro.elkromm.packet;

import org.paternostro.elkromm.ElkronCommand;

/**
 * Copyright Ugo Paternostro 2017-2026. Licensed under the EUPL-1.2 or later.
 */
public class Send extends ElkrommPacket {
    public Send(int plantCode12, int plantCode34, int totalPackets, int index, int dataLength, byte[] data) {
        super(Direction.FROM_CLIENT, plantCode12, plantCode34, 0, 0, 0, ElkronCommand.SEND.getValue(), null);

        if (totalPackets != 0) throw new IllegalArgumentException("Send: totalPackets: expected 0, found " + totalPackets);
        if (index != 0) throw new IllegalArgumentException("Send: index: expected 0, found " + index);
        if (dataLength != 0) throw new IllegalArgumentException("Send: dataLength: expected 0, found " + dataLength);
        if (!(dataLength == 0 && (data == null || data.length == 0))) throw new IllegalArgumentException("Send: data: mismatch in data length");
    }

    public Send(int plantCode12, int plantCode34) {
        super(Direction.FROM_CLIENT, plantCode12, plantCode34, 0, 0, 0, ElkronCommand.SEND.getValue(), null);
    }
}
