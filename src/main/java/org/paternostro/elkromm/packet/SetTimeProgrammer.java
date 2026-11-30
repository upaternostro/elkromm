package org.paternostro.elkromm.packet;

import org.paternostro.elkromm.ElkronCommand;
import org.paternostro.elkromm.serializer.TimeProgrammer;

/**
 * Copyright Ugo Paternostro 2017-2026. Licensed under the EUPL-1.2 or later.
 */
public class SetTimeProgrammer extends ElkrommPacket {
    public SetTimeProgrammer(int plantCode12, int plantCode34, int totalPackets, int index, int dataLength, byte[] data) {
        super(Direction.FROM_CLIENT, plantCode12, plantCode34, totalPackets, index, dataLength, ElkronCommand.SET_TIME_PROGRAMMER.getValue(), data);

        if (totalPackets != 0) throw new IllegalArgumentException("SetTimeProgrammer: totalPackets: expected 0, found " + totalPackets);
        if (index != 0) throw new IllegalArgumentException("SetTimeProgrammer: index: expected 0, found " + index);
        if (!(dataLength == TimeProgrammer.PAYLOAD_SIZE && data != null && data.length == dataLength)) throw new IllegalArgumentException("SetTimeProgrammer: data: mismatch in data length");
    }
}
