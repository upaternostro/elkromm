package org.paternostro.elkromm.packet;

import org.paternostro.elkromm.ElkronCommand;

/**
 * Copyright Ugo Paternostro 2017-2026. Licensed under the EUPL-1.2 or later.
 */
public class ArmDisarmPartition extends ElkrommPacket {
    public ArmDisarmPartition(int plantCode12, int plantCode34, int totalPackets, int index, int dataLength, byte[] data) {
        super(Direction.FROM_CLIENT, plantCode12, plantCode34, totalPackets, index, dataLength, ElkronCommand.ARM_DISARM_PARTITION.getValue(), data);

        if (totalPackets != 0) throw new IllegalArgumentException("ArmDisarmPartition: totalPackets: expected 0, found " + totalPackets);
        if (index != 0) throw new IllegalArgumentException("ArmDisarmPartition: index: expected 0, found " + index);
        if (dataLength != 2) throw new IllegalArgumentException("ArmDisarmPartition: dataLength: expected 2, found " + dataLength);
        if (!(dataLength == 2 && (data == null || data.length == 2))) throw new IllegalArgumentException("ArmDisarmPartition: data: mismatch in data length");
    }
}
