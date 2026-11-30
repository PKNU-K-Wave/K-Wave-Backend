package com.init.kwave.chat.service;

import com.init.kwave.chat.dto.ChatResponse;
import java.util.*;

/** Safety, definitions and unsupported guarantees must precede content-context routing. */
public final class ChatAnswerPolicy {
    private ChatAnswerPolicy() {}
    public static Optional<ChatResponse> answer(String message, String lang) {
        String q=message.toLowerCase(Locale.ROOT);
        if(CatalogIntent.has(q,"allerg(?:y|ies|ic|ens?)|safe to eat|pregnan(?:t|cy)|diabet(?:es|ic)|알레르기|임산부|당뇨|过敏|過敏|妊娠|アレルギー"))
            return reply(lang,"Catalog labels cannot guarantee allergen safety or medical suitability. Check the actual ingredients with the restaurant or a qualified professional.","目录标签不能保证过敏或医疗安全，请向餐厅或专业人士核实实际配料。","登録情報だけでアレルギーや医学的な安全性は保証できません。実際の材料をお店や専門家に確認してください。");
        if(CatalogIntent.has(q,"halal|kosher|할랄|코셔|清真|ハラール|コーシャ"))
            return reply(lang,"The catalog has no verified halal or kosher certification. I cannot recommend dishes as certified. Ask for a dish's recorded ingredients and verify preparation and certification with the restaurant.","目录没有已核实的清真或犹太洁食认证，不能据此推荐认证菜品。可查询配料，并向餐厅核实制作方式和认证。","ハラール・コーシャ認証は未確認です。認証済みとしておすすめできません。材料を確認し、調理方法と認証をお店に問い合わせてください。");
        if(CatalogIntent.has(q,"vegan|비건|ヴィーガン|纯素|純素"))
            return reply(lang,"Vegetarian labels do not establish that a dish is vegan. Tell me a dish name so I can show its recorded ingredients.","素食标签不代表纯素，请提供菜名以查询已记录的配料。","ベジタリアン表示だけではヴィーガンか判断できません。料理名を教えてください。");
        if(CatalogIntent.has(q,"movies?|films?|dramas?|영화|드라마|映画|ドラマ|电影|电视剧")) {
            if(!ChatConstraints.parse(message).excludedMoods().isEmpty())return reply(lang,"Movie emotion intensity is not recorded. I cannot verify that a movie is less sad or intense. Would you prefer a genre filter, such as comedy without horror?","目录没有电影情绪强度，无法核实是否更不悲伤或激烈。可以改用类型筛选，例如喜剧并排除恐怖。","映画の感情の強さは未登録です。悲しさや激しさを保証せず、コメディやホラー除外などのジャンルで探せます。");
            if(CatalogIntent.has(q,"vegetarian|pork|beef|seafood|채식|돼지|소고기|해산물|素食|豚肉|牛肉|ベジタリアン"))return reply(lang,"A food-scene link does not verify dietary suitability. I can show foods in a work, or search stored food labels separately. Which would you like?","美食场景关联不能核实饮食适宜性。可以查询作品中的美食，或单独按饮食标签筛选。您希望哪一种？","作品の料理との関連だけでは食事条件を確認できません。登場料理の一覧と、料理ラベルによる検索のどちらにしますか？");
        }
        String definition=q.replaceAll("[?？!！。.]", "").strip();
        if(definition.matches("(?i)(?:what(?:'s| is)\\s+(?:(?:an?|the)\\s+)?ost|what does ost (?:mean|stand for)|define ost|(?:can you )?explain (?:what )?ost(?: is)?|ost\\s*(?:뜻|가?\\s*뭐야|란|是什么|是什麼|什么意思|とは|の意味))"))
            return reply(lang,"OST means Original Soundtrack: music associated with a film or drama. In K-Wave, linked OST cards lead from a work to its songs and artists. Tell me a title to find its recorded OST.","OST 指影视原声音乐。在 K-Wave，可从作品进入关联歌曲和艺人。提供作品名称即可查询已记录的 OST。","OST は Original Soundtrack の略で、映画やドラマの音楽です。K-Waveでは作品から登録済みの楽曲やアーティストをたどれます。作品名を教えてください。");
        if(definition.matches("(?i)(?:what(?:'s| is) (?:k[- ]?pop)|what does k[- ]?pop mean|define k[- ]?pop|(?:k[- ]?pop|케이팝|ケーポップ)\\s*(?:뜻|이?\\s*뭐야|란|是什么|是什麼|とは|の意味))"))
            return reply(lang,"K-POP means Korean popular music, covering groups, solo artists and different genres. You can browse songs, artists, generations and recorded moods in K-Wave.","K-POP 指韩国流行音乐，包含组合、个人歌手和多种曲风。K-Wave 可按歌曲、艺人、世代和已记录的氛围探索。","K-POPは韓国のポピュラー音楽です。グループやソロ、さまざまなジャンルを含み、K-Waveで楽曲・アーティスト・世代・ムードを探せます。");
        if(CatalogIntent.has(q,"write.*(?:python|code|essay)|javascript|sql query|solve.*equation|weather|stock advice|bitcoin|비트코인|주식 투자|코드 작성|天気予報|天气预报"))
            return reply(lang,"I focus on Korean movies, dramas, music, artists, food and stored trends. Ask me about one of those topics.","我专注于韩国影视、音乐、艺人、美食和已存储的趋势，请询问这些主题。","韓国の映画・ドラマ・音楽・アーティスト・料理・保存済みトレンドを案内します。その分野について質問してください。");
        if(CatalogIntent.has(q,"under \\d+ minutes?|less than \\d+ minutes?|runtime|\\d+.year.old|child.safe|suitable for.*child|rated (?:above|over)|rating (?:above|over)|상영시간|관람등급|儿童适宜|兒童適宜|子供向け|上映時間"))
            return reply(lang,"I cannot verify runtime, age suitability or that rating threshold with the chat filters. I can filter release year and genres instead. Which would you prefer?","聊天筛选不能核实片长、年龄适宜性或该评分条件。可以按发行年份和类型筛选，您希望用哪个条件？","上映時間・対象年齢・その評価条件はチャットで確認できません。公開年やジャンルでは絞り込めます。どちらにしますか？");
        if(ChatConstraints.parse(message).groupGender()!=null)
            return reply(lang,"The catalog does not have a verified group-gender filter. I can browse K-POP groups by generation, or find a named group's members and songs. Which group or generation interests you?","目录没有已核实的组合性别筛选。可以按世代查找组合，或查询指定组合的成员和歌曲。您对哪个组合或世代感兴趣？","グループの性別分類は未確認です。世代でグループを探すか、指定したグループのメンバー・曲を案内できます。どれを探しますか？");
        if(q.matches("(?s).*(?<!\\d)(?:19|20)\\d{2}(?!\\d).*(?<!\\d)(?:19|20)\\d{2}(?!\\d).*"))
            return reply(lang,"I can filter one release or debut year at a time. Which year should I use?","可以按一个发行或出道年份筛选，请选择一个年份。","公開・リリース年またはデビュー年を一つ選んでください。");
        if(CatalogIntent.has(q,"compare|difference between|비교|차이|比较|比較|違い"))
            return reply(lang,"I can show recorded genres, release dates and summaries, but not a subjective comparison. Which title should I open first?","可以查询类型、发行日期和简介，但不能作主观比较。您想先看哪个作品？","登録済みのジャンル・公開日・あらすじは案内できますが、主観的な比較はできません。まずどの作品を見ますか？");
        return Optional.empty();
    }
    private static Optional<ChatResponse> reply(String lang,String en,String zh,String ja){return Optional.of(new ChatResponse(switch(lang){case "zh"->zh;case "ja"->ja;default->en;},List.of(),"catalog"));}
}
