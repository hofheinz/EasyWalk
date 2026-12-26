package io.github.hofheinz.easywalk.core

/** Decides which map to show. Germany and Switzerland have official maps with far more detail. */
enum class Region {
    GERMANY,
    SWITZERLAND,
    ELSEWHERE;

    companion object {
        fun of(p: LatLon): Region = when {
            Borders.switzerland.any { p.isInside(it) } -> SWITZERLAND
            Borders.germany.any { p.isInside(it) } -> GERMANY
            else -> ELSEWHERE
        }
    }
}

internal fun LatLon.isInside(polygon: List<LatLon>): Boolean {
    var inside = false
    var j = polygon.lastIndex
    for (i in polygon.indices) {
        val a = polygon[i]
        val b = polygon[j]
        if ((a.lat > lat) != (b.lat > lat) && lon < (b.lon - a.lon) * (lat - a.lat) / (b.lat - a.lat) + a.lon) inside = !inside
        j = i
    }
    return inside
}

/** Simplified borders from Natural Earth (public domain), exact to about a kilometre. */
private object Borders {
    val switzerland by lazy { SWITZERLAND.map { Polyline.decode(it, 1e4) } }
    val germany by lazy { GERMANY.map { Polyline.decode(it, 1e4) } }

    private val SWITZERLAND = listOf(
        "gir[sdkEvXpDfNhP~YeFpKbQtThBvPvN|JeD`HiJ|@sYpFaL`KuCbOLnN~C~HtGn@hJcGvk@w@xc@_HdKcEvXyEvA{ReAsD|HBbO~Ld`A~WjIrR~Vt]|ApI}H|K`JnG{HtJax@|EsCrLvChKrPpMzFtDJfKeGdQwXdJ_G|JdGrFlP|EjYIrScMPsIhEwVx`@gc@nGmHn[rAjf@vPpu@uF~\\hDvEdRPbHpHhBvJQrfAuBnMyLdTqUnKqJzV{kAbEzD|MdKnHz@xE}JrSwFNgAjKpAl]tF|J`NzIhNzCjKiMbVHd]gHvLzBnYhQjUhH~IzK|DhMzRhJhTjl@`KpJdUb@nL|E`Mtb@bFtAvTcJdLpSvCj@pV}Q~EqXhIcFrIjAdTpNbP~RyGff@fDvWyWsGyI`@yf@tXsRbk@{AhSgUmMcN{PuMgHqMzN}Ate@mHnM|G~PK~I{Ohn@og@lf@uKvPePbl@_IxEgNnAoo@iK{c@y@aMrAsGpGeA|PdDza@jE|OtPpQzCoEhEIzI~H~HxW`[v]fE|KpGrg@pGfKjJzGfJyOvWmQzUw@fSpLnOhZ|D~XjElC~^tC~QpNzIvu@`MxNzJt@LzKxKtB|AxFgA|^uF`]`@vVoLtK_IdRcJt~@vBlIjL|KvEt^zQ~c@|C~RoB|m@pSj_AnAzQoApf@aEpM}Yh_@kd@dPua@jl@kCdMdFnMmBlJcUl@aP{KmEpHsFvp@oIjDmTwDkUyI{\\eUon@ho@gFiBkLoOmImC{Jh@mHfNsOb|A]th@nD`g@fXft@pG`{@dKhSt[~]nGjBv\\uM~CeH_AyMjMgBzJbOjQ~f@|X|^fFfSsEfTXn[zIlj@eXaNeQpPqFiAmRws@aAg\\ka@{Eec@iU}EXiOxOiMv`@{GkGmOrC_FoAiq@}q@uJbNgG|@q{@m{A{Owk@kOuU_Pka@wNcAcItHua@qQqN^qOzI}TgH_Ki]mMgbAwTuh@aMiMsJnF}HkG_Oeb@wIVmCwQyX}g@cY_]eTmi@oNnA{K_C_Q}\\iEyQ{EyCgPdXvBnJ|CjiAwP{IsMiXyJ_@mEoYsIaMaV`JiEyUnDqZuBc^dEg^e@}OvPjJdIqBlH}^hFuJ}Hkk@h@kj@wCkPyOkMuNjHm@iFrE{X{EuIwLvCo@cNyHqAyD`MwSgi@eKeu@_@eMtNfGhCrEAjOvKam@iFas@oCyJaSiTtCap@~OwG?ipAgCa[wKuO_Ic]oFqI{Bw`@zBwa@vMaJ~E{\\aAgz@sLaGqGcRi@wQhS}VwEmKgWDgAiGfE_DyMqBcClWlBh]rIfZHbJ_Ozh@wE_CoMnByMs[oKwC}KiJsH_v@yHxD{B}HbCcZdSwBbBcEmBwFsLgB_CuDx@aGjQqNXoRhEeCzMbK`QmII_`@yBbDiKsDPyOhQqc@x@nJjCAlNmZb@yf@}CwUmIwThDggB|GmGvBun@fgAmjDvMuCzQmQdFgVtI{PnYNnH`EvSfW|SnGlPhTbb@l]`TvI`Tn@h\\yOjLIvTxUxDUdFgs@kAybAlXauBbF`@hB}Gzc@bDvF}FbGoNvM{aAvNeWpJah@yAa\\oHgZkEmE_QcD}IoHJ{d@uJIiM}IkKwNcFaXtS{UbOyYpIiBdTvFjLo@",
    )

    private val GERMANY = listOf(
        "_nw\\yylG|^`ShKySfDjGnFr@dSiBnRjApYpPzDfXxVzIsG|YwHpH}G`T_Kx_A~Ehh@vF`HzZ}JtVbL|\\f@~VlIvHtGrb@b|@xF~S~HbuAdPv_A|`@j}@|F~j@lUhXp\\~r@rO}@tLkJz]_k@``@sRpVej@``@eTpNkOpj@hg@~O|DtOvN|EeIjCya@uC}a@dImNdVcPdV?lNhHpGvJxLy@tKdGj]wDzObUaEbSj@xVuNr]eWz`@oAnNmGlNmNfBoMsFuDaPoVle@}ImEcD`cArFda@vRrd@n@~XcPl_@aUzKi@fInFbb@eDbc@|Eja@sIrHqUyJjO~g@pGgBjKqMtOa@zH|AlNxPoBpsCdFls@zA`FrIfEl@nE_Hz{B`KrRzYhKpGjJ|Ezi@mCn\\fAfM~Ul\\lCmMrCmAdEjD|D|o@tTf\\dCrLc@~M_Pk@uBjLzAvNvT`t@Sb`AoBvGmGjEgF{CaF`AyUd^cId_@}CfCsLkX{H~StIb|@iH`LcTnqACbNjSf\\{@~`@iGbQkDb@mHeEyDxAj@lPnAjHfRoIv]bFdByGpHuGbTwAvYxMjHlInG~WzUrPzPlVhNph@bCtp@c@xA}IiG}CyL_KDcViJgJMeCnJjBlZ|EbI}AvKdDdP_C`EeRrDmDzEoFgMqE{AiFnDq]v]bFbQwAzE{NxEcJjMkIv@jD|OuDld@dCzNoCvKqTdBqFdO|BjQt^l]nD`PL`g@gFdf@{gA|kDwBtn@}GlGiDfgBlIvT|CvUc@xf@mNlZkC@y@oJiQpc@QxOhKrDxBcDH~_@aQlI{McKiEdCYnRkQpNy@`G~BtDrLfBlBvFcBbEeSvBcCbZzB|HxHyDrH~u@|KhJnKvCxMr[nMoBvE~B~N{h@IcJsIgZmBi]bCmWxMpBgE~CfAhGpR]pHxCz@jGiS|Vh@vQpGbRrL`G`Afz@_Fz\\wM`J{Bva@zBv`@nFpI~Hb]vKtOfC`[?hpA_PvGuC`p@`ShTnCxJhF`s@wK`m@@kOiCsEuNgGnF`m@qMuAyb@p`@cEtJeSvBiNeOeII}TvF{[sIcE}JeZz@wMmKiTwBkRsUqRj@{^~YyX|@eK}ByVeOsOkDam@cm@mc@qHuHqTeHqGwg@vFsVwFaOqJqPqCiLcVqPjFwTAkSiDiZiYcJeZa[qf@mUyEyAo\\cQmLmIe_@c{@cc@kWoR}HcLmCfFmGl|@wa@`bBp@zm@{H~r@vFf\\mCbYbBh^cNnOqLxu@{Zd^oDiF_HbC}Bhe@}EtAUbKvE`XrNrIxB`VlMdMqDvSIzt@gP|m@tBtDzHo@|FdRcFvLcPdFaUIMnLeN|l@w@pq@tGrBnSaFjHvI{Cb{@aAjFwG~FqN{C{H|BxBtLwUnIqDtMoJJoa@`s@gF|BwDmBIcJaDuA_\\xc@aMlCwEvIwQjx@jEzb@qVz@_m@iDil@}h@mInHyGuHiR}l@qCnD_BeALiGoLzGqDMmBcEsHj@aSoDcE`X}@zg@wRdf@hBzRiOzHiO`g@ej@f^pGvEue@|Z_SbAsFzIkHcGIfEeY_FoPyJeFpGaImBwEsV}DwBcM`B}DjG}PwYyG{f@sEoJ}Jn@{IkIcBmGd@af@iDyFuGf@eWvT}g@mGiGfK}JdDkHoGoGxq@dDf]uKjNkD_Dw@jKsFaCkGjIoJoJuNs`@iLoJwBj@Udj@iCzK_HfFkBiGqk@`q@bBjj@{PNmBjIuKy@yJ`N_GrAn@oHiD}GmFiBcJ|@iEoDiAuUiD}EkJ_C{KhD_IuDuLzf@_MpAuL}Ct@lUeC`XtFd`@wNR}PrHuMpByDoP~LmWWoJkZa[q[yx@cKsb@yFiHuFbLeHgRaBjMlLb^cDtMqJlC}Ly@mKkDcu@sr@mOs[_Z{GaFlHcd@{Fy^nF{t@vaAuFvA}UuIqJhi@kJhMuPkG_CdEuGbTi@jWuEOsG}LsKa@aKhGwEfMqDeAyVi~AfFal@_Zlf@cFgTjTk|@iAuWnKeM|Dca@vH{@aCmVgEqAaM`DhFws@oPah@eLg}@c@iv@sD}OwYw[}DaLyJ\\sLjR}Sn_AqHf@oEiCgCuRgUaWgEoq@s\\y`@gFyYiY{`@kIwZgBw@gRvImJKiZaPyUgDaOvG{d@`e@tGrLnB`_@qQzrBwGhKo^|EyHtFgJal@sMzW}N{BqEfDwH_U}B}SSiz@bEc`@yAy]tEw^kLkJkmByN_ReJ{o@gr@}SqL}RwDkU_@wk@xDeSfGq\\uMod@NsEgLgJcJmFcA}EtCiMwNwA_VdL{m@gL~MoDvW_BhmC{E`VkPdHim@Dye@qPuDeDjBmd@aL{L{Fb@oCpDmIjYgGh@wp@avAmJip@mEc_BdGkL`AyMmJe{AqNozDrG_q@dU`CtUoPvRwXtG}SxJfDbDmVpEaFfJ|@vD|DpHxWlDpb@xSkJhLgMcCaNrAyPtKmTvJsJnAoRoBkMsPySoT}LmTkBsKbQrAtd@ug@aJcMsLgBuc@fB}JjUoWtFgXfEit@~EeWrC?rPt[nLbIdQxB`b@UlNuBnJmGmNy@ox@`EqLqHqLkZyPuD_p@|b@cYfL}SR}j@eZud@sOsWsR{J_Yk@eZjV}k@hFuVdF{o@cFegAd@aXeGuJeFup@Fmp@qCuIxBoGtA}c@niAqiAt_@gr@zQqGzi@os@lEga@fNcd@bIokA_AcGcGvFeGlV{B`w@{U|bAyLpS{n@rJmVf{@yQrMcSxHoK\\iDxUy[`~@iCveBcHrf@bHzLyAnM}H|TiN|S{|@tr@cFyb@xM_t@yBsLgR{HaViB{QjZ_Jw@wAfNjAxTdLxb@qa@|\\c`@eTyLlCsJor@cZuXr@fMlN~c@oGiCnGxeAgAjUlNvd@oBrOqHxPwL|KgOv@_J}Xy@{`@gC?{Fb[zFzH{EjDaF{@uJ_KnBkLcGsq@oAqsAa]ciAgXiCkM|Na_@~q@eO`OfD``@uChCqGmTui@|\\y\\|gAqNoBac@t[mOnBq_@gJnC_l@oIcx@~C}p@rJcp@`QqcCjDmIlUiHpAaJ[}u@cIc`@zEsKg@{[{Igd@qG{JoBgN_K}NnUaAnEg]d@ke@tE_Y|M_i@tOuL_Gyk@_LnAQyMhFgSpIkMhYoK`KiPpB~FqBxT~HxV`Fx@aBwh@hFmHsByLxBoBvGnC`TqB|c@tE`OhIpP~ZdGdXzEft@fC?fG_ZaT{uCnAuJfRyd@fFnKpWeGjGpBjLdSz@vIlCaCbC`CnHqGzJpG_BuLmFkIml@qZ}By\\oM}[j@oYtTsr@rXqaBv]uv@vBuXaBs[eZww@aLci@_Ces@fC?LzYVuT~DsMyN}j@jCqRhTz\\gCdLfIwEtc@uIzFrCr[sCtItA`NvMvZrgAbV~b@xFlb@sCrGp@pI~Z~_@`XkPbHa\\?k]tRmFp@eH?yK_NiYmMov@}D_kAxCyHdLoGvEsXvSp@tAw^yKiXxK_N?aYzRgWx@{Ja\\}JaIvAcG}NyKzByKkToGfCzBiToDuKsOcJgJwSwFeBgAtCkE_AgSkScG{RaAmWlDes@yQ}sC{GmV`q@eA`IsMqF`EiUjEiFoE_E_QmGiDfC|XyDwCwd@wo@yRa_A_Q}_@sXqUy^qd@e_@{\\mO}HeH}RzB??hCnKiLnE_Z?gmCrEmVyCkMrA_Q|E_GjGpN`A|NkB|aAeFdj@nGbNw@z[~@`EhGxBsCzBrCxKvFwBd@aHzBtCaBlXlCfJbFrDcJnUr@x_@vOnKzHmBiC`PhCfClFcClF`BxEbQtS}I|C`FbJgZhAgN}CkLFvHwGdSwK_I{Ky[qL}BuOer@gCjKiC?oAqJnAiHgC?bEuJgMws@}GhCyAoEy@}UrC?jEtN|MdDaPyKjL_RyC}ErBaMoFqJjHwC|JqM@}UuCiLkTkPgH_OyMsp@vA{NnC|FnFH~LcKjKoa@jKxJrHoAxOyPzQqBbA{a@rC?zB`Pc@mS`RmeAzWsSvG}OpGbPAsN_FiVvAiKzKxKrAkFsAiMtYmS|JwSBuMgC?yKjPgC?}GclAkTgcA`Ew@|AfIzB?f]scAnc@xTdE|OlVe_@zFsXtJqEnFHxF{b@~D_@zK|IxTvk@`GnErFsDfFq[zE_CfLeR[wExU}l@xAuSzGqK?uRlFgVfAgq@eBsPqIcKjE_RbIy@rC|ClKf\\`D__@jZx@nc@oU|i@@zKqCfg@ya@j_@oEdo@iPvUiBzO}Vte@`e@jGv@~ZgF|r@z[x\\~v@rXfcAbg@yKzJrApFlEtGrOxGeFdD{IlEof@rMmSfb@mrAp_@a^dFmQ~M}P~Gkd@`d@iz@lUnPnMxCnEsJtE{Ah\\lXlPj_@xWoBnl@}ZjJtBrH_M|Lmw@~IuHxKDzHdKpK_Hpc@zK|GgEvQsg@dMfOfPxDdTzObe@dAfKhDxSbTrUzb@xIdGfL{@xTg]j_@{G~Xmk@xIcGxNcEnO_@nWnRbK`DbJkB~G{Lf\\wnBjKiTrGmExFhDvu@yGvf@qc@bQfBtB{Cz\\dRjh@bFjJhKjXbB~zAlz@xW`^tJ@vOzHrJ~Jv@bIsBvc@sMx_@{BtTuC`BeJgA_WeMaFjB|Gbi@qBbFcWwNoNXoM~RcErW}P~KrGjDhAbFWtUzCnPmAtLqH`KyCfV~@|RrH|MhWxN~F}g@pBhEpEP~H}NjIwf@pNvBzHjQmA~o@|AnUtRxXh[l`BH`n@xLtUGfRpIjG~K}@zJx\\Qzf@~Fhp@dBnsAxHrXpHgFlGlAzJvQvGaB|Rl^z@rJkC|LcNfOw@rFdOh\\rOdIfCbLcGt_@lb@vShI~GjFjNg@|_@fDj\\kChT`BlIzc@bGlQnZWjToVb~@lDhQv@j^~Ux[gBnh@|E~fAbK|TdPdDtOzi@pUjRxKdR|Ht@~NtNbJ|@~RoD`CvG[rIiEjEe[xJ{IfNoGyFcDv@{@jUwDbOkT|DmD~JeAvl@dNmR|GkA~Fd@dLlQlFmEjK{]vPiUxOsEpV~BnHmD|L{ZdEqD~NmBve@wgBn@_VnEqIbHq@dN~C|Joa@nC{BvT~EzY~QoAnKd_@bEnE~HbFxXjHjFtYoUzQ_o@rEcDhGOrFhDlAqElEjB`N{Z~ZyHvP{KzFaX~]sAdReInNah@nGqK|\\oStE{HlEgp@a@uJ_GxAy@sG~Foa@|Rmd@|OeFnQyZbs@qy@xUcQvEuPd@yd@nFcSla@ql@zI_FpPKpH}GlSwd@rCsMyPkKqAuG~@iMzLg_@[kJzJo@`TmOvIoUrDa_@tu@uk@jGeK",
        "qn|_@iptGzOrIbBbJ|F}IvH_DzCzeAsDjW`Ox_@rDzb@Jnf@{B~TgHlJkTucAaQqC_YdV_Os@zBsi@rChCpXfCgIwHqAaG?eX|GlGzBiTaG`DkN_GuOb@kItGpBlMeXjSmEfUjEzQnKqDjOdT|CxTmGi@{KkJuFfBYtCpFjXjK~P}ApKaK_DsS_PkOqBqHnDyUh`@aLmNuAsJzAwJpa@sX~HqOnYyrA|jA}wB",
        "w}u_@ywcCnGhn@zB?zBkKtH}G{G~QfCjRiBfJuM~IaK{u@a@kVxHkG",
        "ohw_@cgeCyEcVqEctAnCaWzGhcC",
        "q~w_@eijC_Iu[iBu`@ZyeA~AIrFz^~DhkAeChX",
        "_}x_@s~pCsBoqAhF{KHtp@`BbT|It@mAzVkGbAeFcB",
        "i`y_@astCyJ{NoBgYdAys@dC?tHjg@R|P_EhNhFdJuAbI",
        "si}_@yd}EgMeHmJsUaD{XbDuQje@bXDvFgNyBgFvACdDhDjBrGyApCdHI~HoGrR",
        "i|g`@}`nDtAfCfEKdTn[jCpMf@dZwAzK_F|EuD}FuE|FcJyR{D}T[wWfCmZ",
        "qng`@akzE|u@ir@wFpmAxBlJtBoDSnh@eD`FqPt@iAhX~C~NeFfCpAvIsGv@gXoP}LoW_Bg]lLit@~F}N",
        "yji`@su_GhFhNhb@dIxKfPpXfC?fC{Uw@{w@yVkCqCc@}XpIwBcArCpG??|BwK?",
        "aje`@mpjG~XiZnBgNlHlObGdE~VjCeBdS}@cLeCqAsEpAdEfS_AvPeC?{DeVsJyMh@n_@rFxYaPem@iC?KnXhGpM}FdPhCf}@fTfk@`OfM`E`\\vOlAiCqGsC|B}@ca@zSiBxAzHyDrd@oGdUgSyM|G`PzBgCB`R|BdIaKbc@kDxE_GoBs@`H|DjXyChCgCyBP{P}B?mPve@oW{SeC{NhFaRgCiCbCgFkGgZyCfPcE`BmI{AMnGmErGtAba@kOoNuHqo@gC?gCoG{E|WoDzCqCeDmCP~Cr\\wEbKoLlCk@tHaCkMwAey@tG_QrK_EmHcFwHdDeMmSqFiUvT`PtCcL~JzGe@eO}BsD{EwBuCtOgC?sCoG~WkXnH~BlIkKvAwn@uCrCyKeLsC?}SdLsCeL{B?FxFfGpL?f[yI~IeBhNiSxQ~^|z@iAnKmFdAoJkCgN}OkM_EuAz@fF`h@mJ{BiFcMoMwtACmPdDoOzB?rMz`@xG|C~ReF~JyQdDaYaHapApByZdK{Q`OcCbNjOrQlh@bHzDlTyFzMoLpLov@",
        "sfk`@wvaDda@e^xB}JvGx\\wFrMiUfWwRcQaI}W~AEbItP",
        "wml`@_~dDd@wa@`DeMlNeJ`PhKzDvLoDpXpBfOqBfScLlc@cLiK}FcM}C_e@",
        "sep`@ghbDdUtBpJeThCa]}BggCdFtNqAbmAlKlc@?bj@sElHk@hJpG~UdTrFfl@OlI`FgXrCybAgFgL{DqkAin@}QiYbHw\\d@be@bB|C^iPrFcDpGnDfGlXdIxJpKnEpJoD",
        "c`h`@i_gD_Qo{@vEg@hN~CjLlM|DxPC`MeLhMaI{B",
    )
}
