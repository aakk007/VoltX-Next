package voltx.next.model.base;

import java.util.ArrayList;
import java.util.List;

import voltx.next.data.Model;
import voltx.next.model.extensions.ExtensionsHandle;
import voltx.next.model.normal.answerAI.AnswerAI;
import voltx.next.model.normal.base.BaseModel;
import voltx.next.model.task.ancientTree.AncientTree;
import voltx.next.model.task.antAnimalGuess.AntAnimalGuess;
import voltx.next.model.task.antBookRead.AntBookRead;
import voltx.next.model.task.antDodo.AntDodo;
import voltx.next.model.task.antFarm.AntFarm;
import voltx.next.model.task.antForest.AntForestV2;
import voltx.next.model.task.friend.FriendAddModel;
import voltx.next.model.task.friend.FriendCleanupModel;
import voltx.next.model.task.friend.FriendManageModel;
import voltx.next.model.task.antMember.AntMember;
import voltx.next.model.task.antOcean.AntOcean;
import voltx.next.model.task.omegakoiTown.OmegakoiTown;
import voltx.next.model.task.antOrchard.AntOrchard;
import voltx.next.model.task.antSports.AntSports;
import voltx.next.model.task.sesameDog.SesameDog;
import voltx.next.model.task.sesameSports.SesameSports;
import voltx.next.model.task.antStall.AntStall;
import voltx.next.model.task.consumeGold.ConsumeGold;
import voltx.next.model.task.greenFinance.GreenFinance;
import voltx.next.model.task.localTheme.LocalTheme;
import voltx.next.model.task.manual.ManualTaskModel;
import voltx.next.model.task.videoRewards.VideoRewards;
import voltx.next.model.task.dayDaySave.DayDaySave;
import voltx.next.model.task.dailyCash.DailyCash;
import voltx.next.model.task.luckCard.LuckCardStatus;
import voltx.next.model.task.promoprodRewards.PromoprodRewards;
import voltx.next.model.task.healthIslandRewards.HealthIslandRewards;
import voltx.next.model.task.goldenbeans.goldenbeans;
import voltx.next.model.task.protectEcology.ProtectEcology;
import voltx.next.model.task.plantingFlowers.PlantingFlowers;
import voltx.next.model.task.youthPrivilege.YouthPrivilege;
import voltx.next.model.task.other.OtherTask;
import lombok.Getter;

public class ModelOrder {

    @Getter
    private static final List<Class<? extends Model>> clazzList = new ArrayList<>();

    static {
        clazzList.add(BaseModel.class);
        clazzList.add(AntForestV2.class);
        clazzList.add(FriendCleanupModel.class);
        clazzList.add(FriendManageModel.class);
        clazzList.add(FriendAddModel.class);
        clazzList.add(AntFarm.class);
        clazzList.add(AntStall.class);
        clazzList.add(AntOrchard.class);
        clazzList.add(ProtectEcology.class);
        clazzList.add(AncientTree.class);
        clazzList.add(AntAnimalGuess.class);
        clazzList.add(AntBookRead.class);
        clazzList.add(AntDodo.class);
        clazzList.add(AntOcean.class);
        clazzList.add(OmegakoiTown.class);
        clazzList.add(AntSports.class);
        clazzList.add(SesameDog.class);
        clazzList.add(SesameSports.class);
        clazzList.add(AntMember.class);
        clazzList.add(ConsumeGold.class);
        clazzList.add(GreenFinance.class);
        clazzList.add(LocalTheme.class);
        clazzList.add(ManualTaskModel.class);
        clazzList.add(VideoRewards.class);
        clazzList.add(DayDaySave.class);
        clazzList.add(DailyCash.class);
        clazzList.add(LuckCardStatus.class);
        clazzList.add(PromoprodRewards.class);
        clazzList.add(HealthIslandRewards.class);
        clazzList.add(goldenbeans.class);
        clazzList.add(AnswerAI.class);
        clazzList.add(PlantingFlowers.class);
        clazzList.add(YouthPrivilege.class);
        clazzList.add(OtherTask.class);

        ExtensionsHandle.handleAlphaRequest("ModelOrder", "addExtensionsClass", clazzList);
    }
}
