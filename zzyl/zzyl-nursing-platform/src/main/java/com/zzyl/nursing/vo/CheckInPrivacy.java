package com.zzyl.nursing.vo;

/**
 * 对每次单独组装的详情做展示脱敏，不改变入住、家属或合同的存储值。
 *
 * @author zzyl
 */
public final class CheckInPrivacy
{
    private static final String INVALID_LENGTH_MASK = "***";

    private CheckInPrivacy() {}

    public static CheckInDetailVo masked(CheckInDetailVo record)
    {
        if (record == null)
        {
            return null;
        }
        var elder = record.getCheckInElderVo();
        if (elder != null)
        {
            elder.setIdCardNo(mask(elder.getIdCardNo(), 18));
            elder.setPhone(mask(elder.getPhone(), 11));
            elder.setAddress(null);
            elder.setBirthday(null);
            elder.setIdCardPortraitImg(null);
            elder.setIdCardNationalEmblemImg(null);
        }
        if (record.getElderFamilyVoList() != null)
        {
            for (ElderFamilyVo person : record.getElderFamilyVoList())
            {
                person.setName(name(person.getName()));
                person.setPhone(mask(person.getPhone(), 11));
            }
        }
        if (record.getCheckInConfigVo() != null)
        {
            record.getCheckInConfigVo().setInvoiceImage(null);
        }
        var contract = record.getContract();
        if (contract != null)
        {
            contract.setThirdPartyPhone(mask(contract.getThirdPartyPhone(), 11));
            contract.setThirdPartyName(name(contract.getThirdPartyName()));
            contract.setAgreementPath(null);
        }
        return record;
    }

    private static String mask(String value, int length)
    {
        if (value == null || value.isBlank())
        {
            return null;
        }
        if (value.length() != length)
        {
            return INVALID_LENGTH_MASK;
        }
        return value.substring(0, 3) + "*".repeat(length - 7) + value.substring(length - 4);
    }

    private static String name(String name)
    {
        if (name == null || name.isBlank())
        {
            return null;
        }
        int end = name.offsetByCodePoints(0, 1);
        return end == name.length() ? "*" : name.substring(0, end) + "**";
    }
}
