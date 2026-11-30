package org.paternostro.elkromm.packet;

import org.paternostro.elkromm.ElkrommFacade;
import org.paternostro.elkromm.ElkronCommand;

/**
 * Copyright Ugo Paternostro 2017-2026. Licensed under the EUPL-1.2 or later.
 */
public class InputStatus extends ElkrommPacket {
    public InputStatus(int plantCode12, int plantCode34, int totalPackets, int index, int dataLength, byte[] data) {
        super(dataLength == 0 ? Direction.FROM_CLIENT : Direction.TO_CLIENT, plantCode12, plantCode34, totalPackets, index, dataLength, ElkronCommand.INPUT_STATUS.getValue(), data);

        if (totalPackets != 0) throw new IllegalArgumentException("InputStatus: totalPackets: expected 0, found " + totalPackets);
        if (index != 0) throw new IllegalArgumentException("InputStatus: index: expected 0, found " + index);
        if (!(dataLength >= 0 && dataLength <= ElkrommFacade.MAX_LOGICAL_INPUTS)) throw new IllegalArgumentException("InputStatus: dataLength: expected 0..." + ElkrommFacade.MAX_LOGICAL_INPUTS + ", found " + dataLength);
        if (!((dataLength == 0 && (data == null || data.length == 0)) || (dataLength > 0 && data != null && data.length == dataLength))) throw new IllegalArgumentException("InputStatus: data: mismatch in data length");
    }
}
