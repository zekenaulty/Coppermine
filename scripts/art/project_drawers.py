"""Draw the two original Project Table drawer fittings at inventory scale."""
from field_kit import sprite

colors = "x:352c27 d:65462e w:955f37 h:b5834b l:d6a665 s:444a49 i:85918a t:bbc0a9 c:b86c43 p:e9a26b"

sprite("barrel_drawer", colors, [
    "", "", ".....xxxxxxx", "...xxllhhhhhxx", ".xxllhhhhhhwxdx",
    ".xthhhhhwwwxiix", ".xshhhhhhhhxidx", ".xwhwxxxxwhxddx",
    ".xwwxcppcxwxdwx", ".xwwxxccxxwxdwx", ".xwwwwwwwwwxdwx",
    ".xswwwwwwwwxisx", ".xtllllllllxix", ".xxxxxxxxxxx", "", "",
])
sprite("packed_barrel_drawer", colors, [
    "", "....xxxxxxxx", "..xxllhhpphhxx", ".xthhhhcpphwixx",
    ".xhhhhhcpphwidx", ".xiwwiwxwwiwiwx", ".xwcpcwxwcpcxdx",
    ".xwwwwwxwwwwxdx", ".xppccccccccpcx", ".xsssssissssidx",
    ".xhhhwixhhhwxdx", ".xwcpcwxwcpcxdx", ".xwwwwwxwwwwxdx",
    ".xthhhhiswhhix", ".xxxxxxxxxxxx", "",
])
sprite("companion_cargo_rack", colors, [
    "", ".....xxxxx", "....xillltx", "..xxxslilsxxx",
    ".xplllllllllpx", ".xcxddxxddxcxx", ".xcxwhxxhwxcxx",
    ".xcxhlxxlhxcxx", ".xcxttxxttxcxx", ".xcxiixxiixcxx",
    ".xcxwhxxhwxcxx", ".xcxhlxxlhxcxx", ".xplllllllllpx",
    ".xxxxxxxxxxxxx", "", "",
])
