package org.paternostro.elkromm.packet;

import org.paternostro.elkromm.ElkronCommand;

/**
 * Copyright Ugo Paternostro 2017-2026. Licensed under the EUPL-1.2 or later.
 */
public class TimeProgrammer extends ElkrommPacket {
    public TimeProgrammer(int plantCode12, int plantCode34, int totalPackets, int index, int dataLength, byte[] data) {
        super(dataLength == 0 ? Direction.FROM_CLIENT : Direction.TO_CLIENT, plantCode12, plantCode34, totalPackets, index, dataLength, ElkronCommand.TIME_PROGRAMMER.getValue(), data);

        if (totalPackets != 0) throw new IllegalArgumentException("TimeProgrammer: totalPackets: expected 0, found " + totalPackets);
        if (index != 0) throw new IllegalArgumentException("TimeProgrammer: index: expected 0, found " + index);
        if (!((dataLength == 0 && (data == null || data.length == 0)) || (dataLength > 0 && data != null && data.length == dataLength))) throw new IllegalArgumentException("TimeProgrammer: data: mismatch in data length");
    }
}
