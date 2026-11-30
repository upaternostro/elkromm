package org.paternostro.elkromm.packet;

import org.paternostro.elkromm.ElkrommFactory;
import org.paternostro.elkromm.ElkronCommand;

/**
 * Copyright Ugo Paternostro 2017-2026. Licensed under the EUPL-1.2 or later.
 */
public class Login extends ElkrommPacket {
    public Login(int plantCode12, int plantCode34, int totalPackets, int index, int dataLength, byte[] data) {
        super(Direction.FROM_CLIENT, plantCode12, plantCode34, totalPackets, index, dataLength, ElkronCommand.LOGIN.getValue(), data);

        if (totalPackets != 0) throw new IllegalArgumentException("Login: totalPackets: expected 0, found " + totalPackets);
        if (index != 0) throw new IllegalArgumentException("Login: index: expected 0, found " + index);
        if (dataLength != org.paternostro.elkromm.serializer.Login.PAYLOAD_SIZE) throw new IllegalArgumentException("Login: dataLength: expected " + org.paternostro.elkromm.serializer.Login.PAYLOAD_SIZE + ", found " + dataLength);
        if (!(data != null && data.length == org.paternostro.elkromm.serializer.Login.PAYLOAD_SIZE)) throw new IllegalArgumentException("Login: data: mismatch in data length");
    }

    public Login(int plantCode12, int plantCode34, org.paternostro.elkromm.dto.Login login) {
        super(Direction.FROM_CLIENT, plantCode12, plantCode34, 0, 0, 7, ElkronCommand.LOGIN.getValue(), ElkrommFactory.getFactory().getLoginSerializer().serialize(login));
    }
}
