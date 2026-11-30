package org.paternostro.elkromm.packet;

import org.paternostro.elkromm.ElkronCommand;

/**
 * Copyright Ugo Paternostro 2017-2026. Licensed under the EUPL-1.2 or later.
 * 
 * @since 0.6
 */
public class SetExpansions extends ElkrommPacket {
    public SetExpansions(int plantCode12, int plantCode34, int totalPackets, int index, int dataLength, byte[] data) {
        super(Direction.FROM_CLIENT, plantCode12, plantCode34, totalPackets, index, dataLength, ElkronCommand.SET_EXPANSIONS.getValue(), data);

        if (totalPackets <= 0) throw new IllegalArgumentException("SetExpansions: totalPackets: expected more than zero, found " + totalPackets);
        if (index < 0) throw new IllegalArgumentException("SetExpansions: index: expected 0 or more, found " + index);
        if (!(dataLength > 0 && data != null && data.length == dataLength)) throw new IllegalArgumentException("SetExpansions: data: mismatch in data length");
    }
}
