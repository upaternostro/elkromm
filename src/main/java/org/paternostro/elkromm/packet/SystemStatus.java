package org.paternostro.elkromm.packet;

import org.paternostro.elkromm.ElkronCommand;

/**
 * Copyright Ugo Paternostro 2017-2026. Licensed under the EUPL-1.2 or later.
 */
public class SystemStatus extends ElkrommPacket {
    public SystemStatus(int plantCode12, int plantCode34, int totalPackets, int index, int dataLength, byte[] data) {
        super(dataLength == 0 ? Direction.FROM_CLIENT : Direction.TO_CLIENT, plantCode12, plantCode34, 0, 0, dataLength, ElkronCommand.SYSTEM_STATUS.getValue(), data);

        if (totalPackets != 0) throw new IllegalArgumentException("SystemStatus: totalPackets: expected 0, found " + totalPackets);
        if (index != 0) throw new IllegalArgumentException("SystemStatus: index: expected 0, found " + index);
        if (!(dataLength == 0 || dataLength == 1)) throw new IllegalArgumentException("SystemStatus: dataLength: expected 0 or 1, found " + dataLength);
        if (!((dataLength == 0 && (data == null || data.length == 0)) || (dataLength == 1 && data != null && data.length == 1))) throw new IllegalArgumentException("SystemStatus: data: mismatch in data length");
    }
}
