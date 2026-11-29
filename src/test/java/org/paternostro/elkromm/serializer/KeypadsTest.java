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
public class KeypadsTest {
    @Test
    public void test()
    {
        Keypad[]    keypads = new Keypad[1];
        boolean[]   associatedPartitions = { false, false, false, false, false, true, false, false };

        for (int i = 0; i < keypads.length; i++) {
            keypads[i] = new Keypad(i+1, "2.71", 
                                        new Input(i*2 + 1, Input.Configuration.IC_NORMALLY_CLOSED_DOUBLE_BALANCED, Input.Specialization.IS_WAY, Input.Sensitivity.IS_HIGH, Input.Flags.IF_EXCLUSION_ENABLED.getValue(), Input.Video.IV_CAMERA_3, associatedPartitions, "input " + (i*2+1), Input.Delay.ID_30_SECS),
                                        new Input(i*2 + 2, Input.Configuration.IC_NORMALLY_CLOSED_BALANCED, Input.Specialization.IS_DELAYED, Input.Sensitivity.IS_HIGH, Input.Flags.IF_OR_PARTITIONS.getValue(), Input.Video.IV_CAMERA_2, associatedPartitions, "input " + (i*2+2), Input.Delay.ID_20_SECS),
                                    Keypad.Enablings.KE_ENTRY.getValue(), associatedPartitions, Keypad.AudioFeatures.KA_NONE.getValue(), "Keypad " + (i + 1));
        }

        byte[]  data = ElkrommFactory.getFactory().getKeypadsSerializer().serialize(keypads);

        assert data.length == keypads.length * 111 + 4 : "Wrong length";

        Keypad[]    keypads2 = ElkrommFactory.getFactory().getKeypadsSerializer().deserialize(data);

        assert keypads.length == keypads2.length;

        for (int i = 0; i < keypads.length; i++) {
            assert keypads[i].getAddress() == keypads2[i].getAddress() : "Expected address " + keypads[i].getAddress() + " got " + keypads2[i].getAddress();
            assert keypads[i].getVersion().equals(keypads2[i].getVersion()) : "Expected version " + keypads[i].getVersion() + " got " + keypads2[i].getVersion();

            ElkrommTestUtils.assertEquals(keypads[i].getFirstInput(), keypads2[i].getFirstInput());
            ElkrommTestUtils.assertEquals(keypads[i].getSecondInput(), keypads2[i].getSecondInput());
            
            assert keypads[i].getEnablings() == keypads2[i].getEnablings();

            for (int k = 0; k < ElkrommFacade.MAX_PARTITIONS; k++) {
                assert keypads[i].getAssociatedPartitions()[k] == keypads2[i].getAssociatedPartitions()[k];
            }

            assert keypads[i].getAudioFeatures() == keypads2[i].getAudioFeatures();
            assert keypads[i].getName().equals(keypads2[i].getName()) : "Expected name " + keypads[i].getName() + " got " + keypads2[i].getName();
        }
    }
}
