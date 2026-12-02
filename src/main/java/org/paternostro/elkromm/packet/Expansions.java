package org.paternostro.elkromm.packet;

import org.paternostro.elkromm.ElkronCommand;

/**
 * Copyright Ugo Paternostro 2017-2026. Licensed under the EUPL-1.2 or later.
 */
public class Expansions extends ElkrommPacket {
    public Expansions(int plantCode12, int plantCode34, int totalPackets, int index, int dataLength, byte[] data) {
        super(dataLength == 0 ? Direction.FROM_CLIENT : Direction.TO_CLIENT, plantCode12, plantCode34, totalPackets, index, dataLength, ElkronCommand.EXPANSIONS.getValue(), data);

        if (!((totalPackets == 0 && dataLength == 0) || (totalPackets > 0 && dataLength > 0))) throw new IllegalArgumentException("Expansions: totalPackets: expected 0 or greater, found " + totalPackets);
        if (!((index == 0 && dataLength == 0) || (index >= 0 && dataLength > 0))) throw new IllegalArgumentException("Expansions: index: expected 0 or greater, found " + index);
        if (!((dataLength == 0 && (data == null || data.length == 0)) || (dataLength > 0 && data != null && data.length == dataLength))) throw new IllegalArgumentException("Expansions: data: mismatch in data length");
    }
}
