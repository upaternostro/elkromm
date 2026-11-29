package org.paternostro.elkromm.serializer;

import org.junit.Test;
import org.paternostro.elkromm.ElkrommFacade;
import org.paternostro.elkromm.ElkrommFactory;
import org.paternostro.elkromm.ElkrommTestUtils;
import org.paternostro.elkromm.dto.Input;
import org.paternostro.elkromm.dto.Keypad;

/**
 * Copyright Ugo Paternostro 2017-2026. Licensed under the EUPL-1.2 or later.
 */
public class KeypadTest {
    @Test
    public void test()
    {
        boolean[]   associatedPartitions = { false, false, false, false, false, true, false, false };

        Keypad  keypad = new Keypad(1, "2.71", 
                                        new Input(1, Input.Configuration.IC_NORMALLY_CLOSED_DOUBLE_BALANCED, Input.Specialization.IS_WAY, Input.Sensitivity.IS_HIGH, Input.Flags.IF_EXCLUSION_ENABLED.getValue(), Input.Video.IV_CAMERA_3, associatedPartitions, "input 1", Input.Delay.ID_30_SECS),
                                        new Input(2, Input.Configuration.IC_NORMALLY_CLOSED_BALANCED, Input.Specialization.IS_DELAYED, Input.Sensitivity.IS_HIGH, Input.Flags.IF_OR_PARTITIONS.getValue(), Input.Video.IV_CAMERA_2, associatedPartitions, "input 2", Input.Delay.ID_20_SECS),
                                    Keypad.Enablings.KE_ENTRY.getValue(), associatedPartitions, Keypad.AudioFeatures.KA_NONE.getValue(), "Keypad 1" );

        byte[]  data = ElkrommFactory.getFactory().getKeypadSerializer().serialize(keypad);

        assert data.length == 111 : "Wrong length";

        Keypad  keypad2 = ElkrommFactory.getFactory().getKeypadSerializer().deserialize(data);

        assert keypad.getAddress() == keypad2.getAddress() : "Expected address " + keypad.getAddress() + " got " + keypad2.getAddress();
        assert keypad.getVersion().equals(keypad2.getVersion()) : "Expected version " + keypad.getVersion() + " got " + keypad2.getVersion();

        ElkrommTestUtils.assertEquals(keypad.getFirstInput(), keypad2.getFirstInput());
        ElkrommTestUtils.assertEquals(keypad.getSecondInput(), keypad2.getSecondInput());
        
        assert keypad.getEnablings() == keypad2.getEnablings();

        for (int k = 0; k < ElkrommFacade.MAX_PARTITIONS; k++) {
            assert keypad.getAssociatedPartitions()[k] == keypad2.getAssociatedPartitions()[k];
        }

        assert keypad.getAudioFeatures() == keypad2.getAudioFeatures();
        assert keypad.getName().equals(keypad2.getName()) : "Expected name " + keypad.getName() + " got " + keypad2.getName();
    }

}
