package org.paternostro.elkromm.packet;

import org.paternostro.elkromm.ElkronCommand;

/**
 * Copyright Ugo Paternostro 2017-2026. Licensed under the EUPL-1.2 or later.
 */
public class PhoneParameters extends ElkrommPacket {
    public PhoneParameters(int plantCode12, int plantCode34, int totalPackets, int index, int dataLength, byte[] data) {
        super(dataLength == 0 ? Direction.FROM_CLIENT : Direction.TO_CLIENT, plantCode12, plantCode34, totalPackets, index, dataLength, ElkronCommand.PHONE_PARAMETERS.getValue(), data);

        if (totalPackets != 0) throw new IllegalArgumentException("PhoneParameters: totalPackets: expected 0, found " + totalPackets);
        if (index != 0) throw new IllegalArgumentException("PhoneParameters: index: expected 0, found " + index);
        if (!((dataLength == 0 && (data == null || data.length == 0)) || (dataLength > 0 && data != null && data.length == dataLength))) throw new IllegalArgumentException("PhoneParameters: data: mismatch in data length");
    }
}
