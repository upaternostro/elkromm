package org.paternostro.elkromm.serializer;

import org.paternostro.elkromm.ElkrommFactory;

/**
 * {@link org.paternostro.elkromm.dto.SingleKeypad} serializer, DTO &harr; byte array.
 * <p>
 * Payload structure:
 * <p>
 * <table>
 *  <tr><th>Offset</th><th>Meaning</th><th>Note</th><th>Constant</th></tr>
 *  <tr><td>0x00</td><td>Index</td><td>Keypad index</td><td>{@link #INDEX_OFFSET}</td></tr>
 *  <tr><td>0x01-0x6f</td><td>Keypad</td><td>See {@link Keypad}</td><td>{@link #KEYPAD_OFFSET}</td></tr>
 * </table>
 * <p>
 * Copyright Ugo Paternostro 2017-2026. Licensed under the EUPL-1.2 or later.
 * 
 * @see Keypad
 */
public class SingleKeypad implements ElkrommSerializer<org.paternostro.elkromm.dto.SingleKeypad>
{
    /** Payload size */
    public static final int PAYLOAD_SIZE = Keypad.PAYLOAD_SIZE + 1;

    /** Offset of the index */
    public static final int INDEX_OFFSET    = 0x00;

    /** Offset of the keypad, see {@link Keypad} */
    public static final int KEYPAD_OFFSET   = INDEX_OFFSET + 1;

    @Override
    public byte[] serialize(org.paternostro.elkromm.dto.SingleKeypad obj)
    {
        if (obj == null) throw new IllegalArgumentException("Missing mandatory obj");

        byte[]                                                  data = new byte[PAYLOAD_SIZE];
        ElkrommSerializer<org.paternostro.elkromm.dto.Keypad>   kSerializer = ElkrommFactory.getFactory().getKeypadSerializer();

        data[INDEX_OFFSET] = (byte)(obj.getIndex());
        System.arraycopy(kSerializer.serialize(obj.getKeypad()), 0, data, KEYPAD_OFFSET, Keypad.PAYLOAD_SIZE);

        return data;
    }

    @Override
    public org.paternostro.elkromm.dto.SingleKeypad deserialize(byte[] data)
    {
        if (data == null) throw new IllegalArgumentException("Missing mandatory data");
        if (data.length == 0) throw new IllegalArgumentException("Empty mandatory data");
        if (data.length != PAYLOAD_SIZE) throw new IllegalArgumentException("Wrong data size");

        ElkrommSerializer<org.paternostro.elkromm.dto.Keypad>   kSerializer = ElkrommFactory.getFactory().getKeypadSerializer();
        byte[]                                                  kData = new byte[Keypad.PAYLOAD_SIZE];

        System.arraycopy(data, KEYPAD_OFFSET, kData, 0, Keypad.PAYLOAD_SIZE);
        org.paternostro.elkromm.dto.Keypad keypad = kSerializer.deserialize(kData);

        return new org.paternostro.elkromm.dto.SingleKeypad(data[INDEX_OFFSET], keypad);
    }
}
