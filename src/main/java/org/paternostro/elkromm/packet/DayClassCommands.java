package org.paternostro.elkromm.packet;

import org.paternostro.elkromm.ElkronCommand;

/**
 * Copyright Ugo Paternostro 2017-2026. Licensed under the EUPL-1.2 or later.
 */
public class DayClassCommands extends ElkrommPacket {
    public DayClassCommands(int plantCode12, int plantCode34, int totalPackets, int index, int dataLength, byte[] data) {
        super(Direction.FROM_CLIENT, plantCode12, plantCode34, totalPackets, index, dataLength, ElkronCommand.DAY_CLASS_CMDS.getValue(), data);

        if (totalPackets != 0) throw new IllegalArgumentException("DayClassCommands: totalPackets: expected 0, found " + totalPackets);
        if (index != 0) throw new IllegalArgumentException("DayClassCommands: index: expected 0, found " + index);
        if (!(dataLength == 41 && data != null && data.length == dataLength)) throw new IllegalArgumentException("DayClassCommands: data: mismatch in data length");
    }
}
