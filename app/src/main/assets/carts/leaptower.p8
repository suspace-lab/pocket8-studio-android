pico-8 cartridge // http://www.pico-8.com
version 43
__lua__
-- leaptower
-- original pico-8 prototype inspired by
-- one-button vertical platform games

screen_w=128
screen_h=128
wall_w=6
wall_l=wall_w
wall_r=screen_w-wall_w
floor_gap=20
floor_count=100

run_speed=1.0
jump_speed=3.6
wall_jump_speed=1.9
gravity=0.18
fall_speed=3.2
wall_slide_speed=0.4
spike_chance=0.35
cloud_max=6
near_cloud_chance=0.25
cloud_vertical_speed=2

goal_mouth_inset=3
goal_mouth_depth=2

platforms={}
fruits={}
spikes={}
clouds={}

function _init()
 build_tower()
 new_game()
 music(0,500,7)
end

function build_tower()
 platforms={}
 fruits={}
 spikes={}

 -- starting floor
 add_platform(wall_l,116,wall_r-wall_l,0,0)

 for i=1,floor_count do
  local y=116-i*floor_gap
  local x=0
  local w=0
  local kind=0

  if i==floor_count then
   -- tower roof / goal
   x=wall_l+22
   w=wall_r-wall_l-44
   kind=2
  elseif i%20==0 then
   -- wide checkpoint floor
   x=28
   w=72
   kind=1
  elseif i%2==0 then
   x=10+(i*7)%14
   w=44-(i%3)*3
  else
   x=70-(i*5)%12
   w=44-(i%3)*3
  end

  add_platform(x,y,w,kind,i)

  if kind==0 then
   add(fruits,{
    x=x+w/2-2,
    y=y-10,
    taken=false
   })

   -- keep the first two floors safe, then place at most
   -- one spike near either edge of a normal platform
   if i>2 and rnd(1)<spike_chance then
    local spike_x=x+2
    if rnd(1)<0.5 then
     spike_x=x+w-10
    end

    add(spikes,{
     x=spike_x,
     y=y-8
    })
   end
  end
 end
end

function add_platform(x,y,w,kind,floor)
 add(platforms,{
  x=x,
  y=y,
  w=w,
  h=4,
  kind=kind,
  floor=floor
 })
end

function new_game()
 for f in all(fruits) do
  f.taken=false
 end

 score=0
 mode="play"
 win_timer=0
 death_timer=0
 banner_timer=180
 banner_text="jump x2 / wall slide"
 checkpoint={x=16,y=116,floor=0}
 cam_y=0
 make_player(checkpoint.x,checkpoint.y)
 init_clouds()
end

function make_player(x,floor_y)
 player={
  x=x,
  y=floor_y-8,
  w=8,
  h=8,
  vx=run_speed,
  vy=0,
  dir=1,
  grounded=true,
  coyote=5,
  jump_buffer=0,
  jumps_left=2,
  wall_dir=0,
  wall_lock=0
 }
end

function init_clouds()
 clouds={}

 -- start with zero, one or two scattered clouds
 for i=1,flr(rnd(3)) do
  spawn_cloud(true)
 end

 schedule_cloud_spawn()
end

function spawn_cloud(scattered)
 local c={near=rnd(1)<near_cloud_chance}
 randomize_cloud(c)

 if scattered then
  c.x=rnd(180)-44
 elseif c.speed>0 then
  c.x=-cloud_width(c)
 else
  c.x=136
 end

 add(clouds,c)
end

function schedule_cloud_spawn()
 -- normally wait 1..8 seconds; sometimes add a long quiet gap
 cloud_spawn_timer=60+flr(rnd(420))
 if rnd(1)<0.25 then
  cloud_spawn_timer+=300+flr(rnd(600))
 end
end

function randomize_cloud(c)
 c.y=rnd(148)-10

 -- distant dark clouds are small; nearby bright clouds are large
 if c.near then
  c.depth=0.11+rnd(0.07)
  c.size=2+flr(rnd(3))
 else
  c.depth=0.04+rnd(0.06)
  c.size=flr(rnd(2))
 end

 -- distant clouds move faster; nearby clouds move slower
 c.speed=0.17-c.depth*0.65+rnd(0.02)

 if rnd(1)<0.5 then
  c.speed=-c.speed
 end
end

function update_clouds()
 cloud_spawn_timer-=1

 if cloud_spawn_timer<=0 then
  if #clouds<cloud_max then
   spawn_cloud(false)
  end
  schedule_cloud_spawn()
 end

 -- remove clouds after they completely leave the screen
 for i=#clouds,1,-1 do
  local c=clouds[i]
  c.x+=c.speed

  if c.speed>0 and c.x>136 then
   deli(clouds,i)
  elseif c.speed<0 and c.x<-cloud_width(c) then
   deli(clouds,i)
  end
 end
end

function cloud_width(c)
 return 24+c.size*5
end

function cloud_screen_y(c)
 -- cam_y decreases while climbing, so subtracting it makes
 -- clouds travel downward; distant clouds use stronger parallax
 local parallax=(0.22-c.depth)*cloud_vertical_speed
 return (c.y-cam_y*parallax)%160-16
end

function _update60()
 update_clouds()

 if mode=="play" then
  update_play()
 elseif mode=="dead" then
  death_timer-=1
  if death_timer<=0 then
   respawn()
  end
 elseif mode=="win" then
  win_timer+=1

  -- sink two pixels into the cup before showing results
  if win_timer<=16 then
   player.y+=0.125
  end

  if win_timer>30 and jump_pressed() then
   build_tower()
   new_game()
  end
 end
end

function update_play()
 if banner_timer>0 then
  banner_timer-=1
 end

 if jump_pressed() then
  player.jump_buffer=6
  sfx(0,3)
 else
  player.jump_buffer=max(0,player.jump_buffer-1)
 end

 if player.grounded then
  player.coyote=5
  player.jumps_left=2
  player.wall_dir=0
 else
  player.coyote=max(0,player.coyote-1)
  -- walking off a ledge still leaves one air jump
  if player.coyote==0 and player.jumps_left==2 then
   player.jumps_left=1
  end
 end

 if player.jump_buffer>0 then
  try_jump()
 end

 move_player()
 check_spikes()

 if mode!="play" then
  return
 end

 collect_fruits()
 update_camera()

 if player.y-cam_y>140 then
  kill_player()
 end
end

function jump_pressed()
 return btnp(4) or btnp(5)
end

function try_jump()
 local p=player
 local jumped=false

 -- a wall jump takes priority over the normal air jump
 if p.wall_dir!=0 and p.jumps_left>0 then
  local away=-p.wall_dir
  p.dir=away
  p.vx=away*wall_jump_speed
  p.vy=-jump_speed
  p.wall_dir=0
  p.wall_lock=8
  p.grounded=false
  p.coyote=0
  -- clinging refreshed both jumps; wall jump uses the first
  p.jumps_left=1
  jumped=true
 elseif p.coyote>0 then
  -- first jump: ground or coyote time
  p.vy=-jump_speed
  p.grounded=false
  p.coyote=0
  p.jumps_left=1
  jumped=true
 elseif p.jumps_left>0 then
  -- second jump in open air
  p.vy=-jump_speed
  p.jumps_left-=1
  jumped=true
 end

 if jumped then
  p.jump_buffer=0
 end
end

function move_player()
 local old_y=player.y

 player.wall_lock=max(0,player.wall_lock-1)

 -- automatic horizontal movement
 if player.wall_dir==0 then
  local target=player.dir*run_speed
  player.vx+=(target-player.vx)*0.25
  player.x+=player.vx
 else
  -- stay attached to the wall until jumping or landing
  player.vx=0
  if player.wall_dir<0 then
   player.x=wall_l
  else
   player.x=wall_r-player.w
  end
 end

 local touched_wall=0
 if player.x<wall_l then
  player.x=wall_l
  touched_wall=-1
 elseif player.x+player.w>wall_r then
  player.x=wall_r-player.w
  touched_wall=1
 elseif player.wall_dir!=0 then
  touched_wall=player.wall_dir
 end

 if touched_wall!=0 then
  if not player.grounded and player.wall_lock==0 then
   -- refresh the full double jump only when first attaching
   if player.wall_dir==0 then
    player.jumps_left=2
   end
   player.wall_dir=touched_wall
   player.dir=touched_wall
   player.vx=0
  elseif player.grounded then
   -- on the floor, walls still act as turn-around points
   player.dir=-touched_wall
   player.vx=player.dir*run_speed
  end
 end

 -- gravity
 player.vy=min(player.vy+gravity,fall_speed)
 if player.wall_dir!=0 and player.vy>wall_slide_speed then
  player.vy=wall_slide_speed
 end
 player.y+=player.vy
 player.grounded=false

 -- the goal only triggers when falling into the trophy mouth
 if check_goal_entry(old_y) then
  return
 end

 -- platforms are one-way: only land while falling
 if player.vy>=0 then
  local hit=nil
  local old_bottom=old_y+player.h
  local new_bottom=player.y+player.h

  for p in all(platforms) do
   if old_bottom<=p.y and new_bottom>=p.y
    and player.x+player.w>p.x
    and player.x<p.x+p.w then
    if hit==nil or p.y<hit.y then
     hit=p
    end
   end
  end

  if hit!=nil then
   player.y=hit.y-player.h
   player.vy=0
   player.grounded=true
   player.wall_dir=0
   player.jumps_left=2
   land_on(hit)
  end
 end
end

function land_on(p)
 if p.kind==1 and p.y<checkpoint.y then
  checkpoint={
   x=p.x+p.w/2-player.w/2,
   y=p.y,
   floor=p.floor
  }
  banner_text="checkpoint "..p.floor
  banner_timer=90
 end
end

function goal_position()
 local roof=platforms[#platforms]
 return roof.x+roof.w/2-8,roof.y-16
end

function check_goal_entry(old_y)
 if player.vy<0 then
  return false
 end

 local gx,gy=goal_position()
 local mouth_y=gy+goal_mouth_depth
 local center_x=player.x+player.w/2
 local old_bottom=old_y+player.h
 local new_bottom=player.y+player.h

 if old_bottom<=mouth_y
  and new_bottom>=mouth_y
  and center_x>=gx+goal_mouth_inset
  and center_x<=gx+16-goal_mouth_inset then
  player.x=gx+8-player.w/2
  player.y=mouth_y-player.h
  player.vx=0
  player.vy=0
  player.grounded=false
  player.wall_dir=0
  mode="win"
  win_timer=0
  return true
 end

 return false
end

function collect_fruits()
 for f in all(fruits) do
  if not f.taken
   and boxes_overlap(
    player.x,player.y,player.w,player.h,
    f.x,f.y,5,6
   ) then
   f.taken=true
   score+=1
  end
 end
end

function check_spikes()
 for s in all(spikes) do
  -- sprite 19 has transparent pixels around the spike,
  -- so use a tighter damage box around visible pixels
  if boxes_overlap(
   player.x,player.y,player.w,player.h,
   s.x+3,s.y+2,3,6
  ) then
   kill_player()
   return
  end
 end
end

function kill_player()
 if mode=="play" then
  mode="dead"
  death_timer=28
 end
end

function boxes_overlap(ax,ay,aw,ah,bx,by,bw,bh)
 return ax<bx+bw and ax+aw>bx
  and ay<by+bh and ay+ah>by
end

function update_camera()
 -- camera only travels upward
 if player.y-cam_y<52 then
  cam_y=player.y-52
 end
end

function respawn()
 make_player(checkpoint.x,checkpoint.y)
 cam_y=min(0,checkpoint.y-100)
 mode="play"
 banner_text="floor "..checkpoint.floor
 banner_timer=60
end

function _draw()
 draw_background()

 camera(0,flr(cam_y))

 for p in all(platforms) do
  draw_platform(p)
 end

 for s in all(spikes) do
  draw_spike(s)
 end

 for f in all(fruits) do
  if not f.taken then
   draw_fruit(f)
  end
 end

 draw_player()
 -- draw the trophy in front so the player looks inside it
 draw_goal()

 camera()
 draw_tower_walls()
 draw_hud()

 if mode=="dead" then
  print_centered("missed!",58,8)
 elseif mode=="win" and win_timer>30 then
  rectfill(15,41,112,88,0)
  rect(15,41,112,88,10)
  print_centered("tower cleared!",50,10)
  print_centered("fruit "..score.."/"..#fruits,62,7)
  print_centered("press jump",76,6)
 end
end

-- all placeholder art lives below this line.
-- replace these functions with spr()/sspr() calls.

function draw_background()
 cls(12)

 -- distant dark clouds are always drawn first
 for c in all(clouds) do
  if c.depth<=0.1 then
   draw_cloud(c,cloud_screen_y(c))
  end
 end

 -- nearby bright clouds always appear above dark clouds
 for c in all(clouds) do
  if c.depth>0.1 then
   draw_cloud(c,cloud_screen_y(c))
  end
 end
end

function draw_cloud(c,sy)
 local x=flr(c.x)
 local y=flr(sy)
 local s=c.size
 local colour=6

 if c.depth>0.1 then
  colour=7
 end

 circfill(x+4+s,y+6,4+s,colour)
 circfill(x+10+s*2,y+3,5+s,colour)
 circfill(x+18+s*4,y+6,4+s,colour)
 rectfill(x+4,y+5,x+18+s*4,y+9+s,colour)
end

function draw_tower_walls()
 rectfill(0,0,wall_l-1,127,5)
 rectfill(wall_r,0,127,127,5)
 line(wall_l-1,0,wall_l-1,127,6)
 line(wall_r,0,wall_r,127,6)
end

function draw_platform(p)
 local sprite=16

 if p.kind==1 then
  sprite=17
 elseif p.kind==2 then
  sprite=18
 end

 local sx=(sprite%16)*8
 local sy=flr(sprite/16)*8

 for x=p.x,p.x+p.w-1,8 do
  local tile_w=min(8,p.x+p.w-x)

  sspr(
   sx,sy,tile_w,8,
   x,p.y,tile_w,8
  )
 end
end

function draw_fruit(f)
 spr(5,f.x-1,f.y-1)
end

function draw_spike(s)
 spr(19,s.x,s.y)
end

function draw_goal()
 local x,y=goal_position()
 spr(33,x,y,2,2)
end

function draw_player()
 if mode=="dead" and death_timer%4<2 then
  return
 end

 local p=player
 local body_colour=8
 if p.wall_dir!=0 then
  body_colour=10
 end

 local p=player
 local sprite=1

 if p.wall_dir!=0 then
  sprite=4
 elseif not p.grounded then
  sprite=3
 else
  sprite=flr(t()*8)%2+1
 end

 spr(sprite,p.x,p.y,1,1,p.dir<0)

 end

function draw_hud()
 local floor=max(0,flr((116-(player.y+player.h))/floor_gap))
 rectfill(7,2,120,9,0)
 print("floor "..floor.."/"..floor_count,10,4,7)
 print("fruit "..score.."/"..#fruits,76,4,7)

 if banner_timer>0 and mode=="play" then
  print_centered(banner_text,113,7)
 end
end

function print_centered(text,y,colour)
 print(text,64-#text*2,y,colour)
end
__gfx__
0000000000000000000000000000aaaa0000aaaa0000004000000000000000000000000000000000000000000000000000000000000000000000000000000000
000000000000aaaa0000aaaa0000a99b0000a99b0000040000000000000000000000000000000000000000000000000000000000000000000000000000000000
000000000000a99b0000a99b0000999900009999000040b000000000000000000000000000000000000000000000000000000000000000000000000000000000
0000000000009999000099990000e888000088880085480000000000000000000000000000000000000000000000000000000000000000000000000000000000
000000000000e8880000e8880008e1110008811e0888888000000000000000000000000000000000000000000000000000000000000000000000000000000000
000000000008e1110008e111000811c10888111108e8888000000000000000000000000000000000000000000000000000000000000000000000000000000000
00000000008811110088111100880c000000011108e8888000000000000000000000000000000000000000000000000000000000000000000000000000000000
000000000000c00c00000cc0000000000000000c0088880000000000000000000000000000000000000000000000000000000000000000000000000000000000
11111111aaaaaaaa8888888800000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000
ddddddddaaaaaaaa8888888800000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000
5555555594949494aeaeaeae00007000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000
5555555549494949eaeaeaea0005d700000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000
5555555594949494aeaeaeae0005d700000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000
00000000000000000000000000056700000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000
000000000000000000000000005d6670000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000
000000000000000000000000005d6670000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000
00000000999999999999999900000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000
000000009444ff7ff444445900000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000
00000000099999999999999000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000
00000000099999999999999000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000
00000000099999999999f99000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000
0000000009999999999af99000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000
000000000099999999a7f90000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000
000000000049999999af990000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000
00000000000499999f99900000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000
00000000000049999999000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000
00000000000000499900000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000
00000000000000099000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000
00000000000000099000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000
00000000000000a99900000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000
0000000000007a9ff444000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000
00000000007a99999999990000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000
__sfx__
0001000013330173301e33022330253301f33018330123300d3200832004300013000030024000200001d0001800016000120000f0000c0000900007000040000300002000010000000000000000000000000000
000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000
000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000
000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000
000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000
000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000
000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000
000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000
000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000
000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000
000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000
000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000
000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000
000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000
000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000
000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000
0008000034350000003735000000393500000037350000003435000000323500000030350000003235000000343500000037350000003c350000003b350000003935000000373500000034350000003235000000
00080000373500000039350000003c350000003b35000000393500000037350000003435000000373500000039350000003c350000003b3500000039350000003735000000343500000032350000003735000000
0008000039350000003c35000000393500000037350000003435000000373500000039350000003c350000003b350000003935000000373500000034350000003235000000343500000037350000003935000000
000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000
0008000018030180301803018030180301803018030180301f0301f0301f0301f0301f0301f0301f0301f03021030210302103021030210302103021030210301d0301d0301d0301d0301d0301d0301d0301d030
000800001d0301d0301d0301d0301d0301d0301d0301d0301f0301f0301f0301f0301f0301f0301f0301f03018030180301803018030180301803018030180301f0301f0301f0301f0301f0301f0301f0301f030
000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000
000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000
0008000018653000003c6250000030645000003c6250000018653000003c6250000030645000003c6250000018653000003c6250000030645000003c6250000018653000003c6250000030645000003c62500000
0008000018653000003c6250000030645000003c6250000018653000003c6250000030645000003c6250000018653000003c6250000030645000003c62500000186533c6353c6253c635306453c6353c6253c635
__music__
01 10141840
00 11141840
00 12151840
02 11141940
