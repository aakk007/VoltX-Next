package voltx.next.data;

import voltx.next.entity.AlipayGoldenBeansMallItem;
import voltx.next.entity.AlipayGoldTicketTaskList;
import voltx.next.entity.AlipayWelfareFundTaskList;
import voltx.next.util.FileUtil;
import voltx.next.util.StringUtil;
import voltx.next.util.idMap.AnimalIdMap;
import voltx.next.util.idMap.AntDodoTaskListMap;
import voltx.next.util.idMap.AntFarmDoFarmTaskListMap;
import voltx.next.util.idMap.AntFarmDrawMachineTaskListMap;
import voltx.next.util.idMap.AntKitchenTaskListMap;
import voltx.next.util.idMap.AntForestHuntTaskListMap;
import voltx.next.util.idMap.AntForestVitalityTaskListMap;
import voltx.next.util.idMap.AntMemberTaskListMap;
import voltx.next.util.idMap.AntOceanAntiepTaskListMap;
import voltx.next.util.idMap.AntOceanFishBlackListMap;
import voltx.next.util.idMap.AntOrchardTaskListMap;
import voltx.next.util.idMap.AntSportsTaskListMap;
import voltx.next.util.idMap.AntStallTaskListMap;
import voltx.next.util.idMap.BeachIdMap;
import voltx.next.util.idMap.CooperationIdMap;
import voltx.next.util.idMap.FarmOrnamentsIdMap;
import voltx.next.util.idMap.GameCenterMallItemMap;
import voltx.next.util.idMap.GoldenBeansTaskListMap;
import voltx.next.util.idMap.GoldenBeansMallItemMap;
import voltx.next.util.idMap.MarathonIdMap;
import voltx.next.util.idMap.MemberBenefitIdMap;
import voltx.next.util.idMap.MemberCreditSesameTaskListMap;
import voltx.next.util.idMap.MonopolyTaskListMap;
import voltx.next.util.idMap.NewAncientTreeIdMap;
import voltx.next.util.idMap.OrchardChouChouLeTaskListMap;
import voltx.next.util.idMap.PathThemeMapListMap;
import voltx.next.util.idMap.PlantSceneIdMap;
import voltx.next.util.idMap.PromiseSimpleTemplateIdMap;
import voltx.next.util.idMap.ReserveIdMap;
import voltx.next.util.idMap.TreeIdMap;
import voltx.next.util.idMap.UserIdMap;
import voltx.next.util.idMap.VitalityBenefitIdMap;
import voltx.next.util.idMap.GoldTicketTaskListMap;
import voltx.next.util.idMap.WelfareFundTaskListMap;
import voltx.next.util.idMap.ForestHuntIdMap;
import voltx.next.util.idMap.rpcRequestMap;

/**
 * 配置相关的预加载逻辑（原 SettingsActivity / NewSettingsActivity 中的初始化）。
 * miuix Compose 界面复用同一套数据，必须在这里完成 IdMap 加载与 ConfigV2.load，
 * 否则 SELECT_ONE / SELECT 等字段的选项列表为空。
 */
public final class ConfigPreload {

    private ConfigPreload() {
    }

    public static void prepare(String userId) {
        UserIdMap.setCurrentUserId(userId);
        UserIdMap.load(userId);
        if (ConfigV2.isGlobalPage(userId)) {
            // 全局配置页与好友相关的选项需要显示所有账号的好友
            UserIdMap.loadAllAccountsFriends();
        }
        CooperationIdMap.load(userId);
        VitalityBenefitIdMap.load(userId);
        GameCenterMallItemMap.load(userId);
        FarmOrnamentsIdMap.load(userId);
        MemberBenefitIdMap.load(userId);
        PromiseSimpleTemplateIdMap.load(userId);
        TreeIdMap.load();
        ReserveIdMap.load();
        AnimalIdMap.load();
        MarathonIdMap.load();
        NewAncientTreeIdMap.load();
        BeachIdMap.load();
        PlantSceneIdMap.load();
        rpcRequestMap.load();
        ForestHuntIdMap.load();
        MemberCreditSesameTaskListMap.load();
        AntForestVitalityTaskListMap.load();
        AntForestHuntTaskListMap.load();
        AntFarmDoFarmTaskListMap.load();
        AntFarmDrawMachineTaskListMap.load();
        AntKitchenTaskListMap.load();
        AntDodoTaskListMap.load();
        AntOceanAntiepTaskListMap.load();
        AntOceanFishBlackListMap.load();
        AntOrchardTaskListMap.load();
        OrchardChouChouLeTaskListMap.load();
        AntStallTaskListMap.load();
        AntSportsTaskListMap.load();
        PathThemeMapListMap.load();
        AntMemberTaskListMap.load();
        GoldenBeansTaskListMap.load();
        GoldenBeansMallItemMap.load();
        // 候选实体的静态缓存是注入进程写的，App 进程必须清一次才会重建
        AlipayGoldenBeansMallItem.clear();
        WelfareFundTaskListMap.load();
        AlipayWelfareFundTaskList.clear();
        GoldTicketTaskListMap.load();
        AlipayGoldTicketTaskList.clear();
        MonopolyTaskListMap.load();
        ConfigV2.load(userId);
    }

    public static boolean isEmpty(String userId) {
        return StringUtil.isEmpty(userId);
    }

    public static java.io.File getConfigFile(String userId) {
        if (ConfigV2.isGlobalPage(userId)) {
            return FileUtil.getGlobalConfigV2File();
        }
        if (StringUtil.isEmpty(userId)) {
            return FileUtil.getDefaultConfigV2File();
        }
        return FileUtil.getConfigV2File(userId);
    }
}
