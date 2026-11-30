package org.paternostro.elkromm.packet;

import org.paternostro.elkromm.ElkronCommand;

/**
 * Copyright Ugo Paternostro 2017-2026. Licensed under the EUPL-1.2 or later.
 */
public class SetPhoneNumbers extends ElkrommPacket {
    public SetPhoneNumbers(int plantCode12, int plantCode34, int totalPackets, int index, int dataLength, byte[] data) {
        super(Direction.FROM_CLIENT, plantCode12, plantCode34, totalPackets, index, dataLength, ElkronCommand.SET_PHONE_NUMBERS.getValue(), data);

        if (totalPackets != 2) throw new IllegalArgumentException("SetPhoneNumbers: totalPackets: expected 2, found " + totalPackets);
        if (!(index >= 0 && index <= 2)) throw new IllegalArgumentException("SetPhoneNumbers: index: expected 0...2, found " + index);
        if (!(dataLength > 0 && data != null && data.length == dataLength)) throw new IllegalArgumentException("SetPhoneNumbers: data: mismatch in data length");
    }
}
