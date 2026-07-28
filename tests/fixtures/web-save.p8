pico-8 cartridge // http://www.pico-8.com
version 42
__lua__
cartdata("pixtridge_html_test")
local saved=dget(0)
dset(0,saved+1)

function _draw()
  cls(saved+1)
end
__gfx__
00000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000
