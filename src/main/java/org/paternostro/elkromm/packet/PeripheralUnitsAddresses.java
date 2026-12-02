package org.paternostro.elkromm.packet;

import org.paternostro.elkromm.ElkronCommand;

/**
 * Copyright Ugo Paternostro 2017-2026. Licensed under the EUPL-1.2 or later.
 */
public class PeripheralUnitsAddresses extends ElkrommPacket {
    public PeripheralUnitsAddresses(int plantCode12, int plantCode34, int totalPackets, int index, int dataLength, byte[] data) {
        super(dataLength == 0 ? Direction.FROM_CLIENT : Direction.TO_CLIENT, plantCode12, plantCode34, totalPackets, index, dataLength, ElkronCommand.PERIPHERAL_UNITS_ADDRESSES.getValue(), data);

        if (totalPackets != 0) throw new IllegalArgumentException("PeripheralunitsAddresses: totalPackets: expected 0, found " + totalPackets);
        if (index != 0) throw new IllegalArgumentException("PeripheralunitsAddresses: index: expected 0, found " + index);
        if (!((dataLength == 0 && (data == null || data.length == 0)) || (dataLength >= 3 && data != null && data.length == dataLength))) throw new IllegalArgumentException("PeripheralunitsAddresses: data: mismatch in data length");
    }
}
