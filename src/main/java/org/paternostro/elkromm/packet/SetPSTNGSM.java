package org.paternostro.elkromm.packet;

import org.paternostro.elkromm.ElkronCommand;
import org.paternostro.elkromm.serializer.PSTNGSM;

/**
 * Copyright Ugo Paternostro 2017-2026. Licensed under the EUPL-1.2 or later.
 */
public class SetPSTNGSM extends ElkrommPacket {
    public SetPSTNGSM(int plantCode12, int plantCode34, int totalPackets, int index, int dataLength, byte[] data) {
        super(Direction.FROM_CLIENT, plantCode12, plantCode34, totalPackets, index, dataLength, ElkronCommand.SET_PSTN_GSM.getValue(), data);

        if (totalPackets != 0) throw new IllegalArgumentException("SetPSTNGSM: totalPackets: expected 0, found " + totalPackets);
        if (index != 0) throw new IllegalArgumentException("SetPSTNGSM: index: expected 0, found " + index);
        if (!(dataLength == PSTNGSM.PAYLOAD_SIZE && data != null && data.length == dataLength)) throw new IllegalArgumentException("SetPSTNGSM: data: mismatch in data length");
    }
}
