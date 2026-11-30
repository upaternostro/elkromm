package org.paternostro.elkromm.packet;

import org.paternostro.elkromm.ElkronCommand;

/**
 * Copyright Ugo Paternostro 2017-2026. Licensed under the EUPL-1.2 or later.
 */
public class KeypadProgramming extends ElkrommPacket {
    public KeypadProgramming(int plantCode12, int plantCode34, int totalPackets, int index, int dataLength, byte[] data) {
        super(Direction.FROM_CLIENT, plantCode12, plantCode34, totalPackets, index, dataLength, ElkronCommand.KEYPAD_PROGRAMMING.getValue(), data);

        if (totalPackets != 0) throw new IllegalArgumentException("KeypadProgramming: totalPackets: expected 0, found " + totalPackets);
        if (index != 0) throw new IllegalArgumentException("KeypadProgramming: index: expected 0, found " + index);
        if (!(dataLength > 0 && data != null && data.length == dataLength)) throw new IllegalArgumentException("KeypadProgramming: data: mismatch in data length");
    }
}
