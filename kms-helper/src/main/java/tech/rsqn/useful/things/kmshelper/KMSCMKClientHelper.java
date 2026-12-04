package tech.rsqn.useful.things.kmshelper;

import software.amazon.awssdk.services.kms.KmsClient;
import software.amazon.awssdk.services.kms.model.AliasListEntry;
import software.amazon.awssdk.services.kms.model.GenerateDataKeyResponse;

import java.util.List;

/**
 * CMK helper over AWS KMS.
 * <p>
 * API break in 1.0.103: AWS SDK v2 types ({@link KmsClient},
 * {@link GenerateDataKeyResponse}, {@link AliasListEntry}).
 */
public interface KMSCMKClientHelper {

    byte[] encrypt(String kmsCMKArnAliasOrId, byte[] plainTextDEK);

    byte[] decrypt(byte[] cryptTextDEK);

    GenerateDataKeyResponse generateDataKey(String kmsCMKArnAliasOrId);

    byte[] generateRandom(int noBytes);

    List<AliasListEntry> listAliases();

    KmsClient kmsClient(); // for local and tests

}
