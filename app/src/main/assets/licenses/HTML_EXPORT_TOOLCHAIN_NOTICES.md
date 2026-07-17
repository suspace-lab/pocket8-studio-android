# HTML export toolchain notices

The standalone HTML player contains WebAssembly generated with Emscripten 6.0.1 and linked with parts of its system libraries. It also contains the pinned FAKE-08 core and the runtime components listed in the main Pocket-8 Studio third-party notices.

## Emscripten

Copyright © 2010–2014 Emscripten authors.

Emscripten is offered under both the MIT License and the University of Illinois/NCSA Open Source License. Under the MIT option, permission is granted, free of charge, to any person obtaining a copy of the software and associated documentation files to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies, provided that the copyright and permission notice are included in all copies or substantial portions. The software is provided “as is”, without warranty of any kind.

Under the University of Illinois/NCSA option, permission is granted, free of charge, to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies, provided source redistributions retain the copyright notice and conditions; binary redistributions reproduce them in documentation and/or other materials; and the names of Mozilla and contributors are not used for endorsement without permission. The software is provided “as is”, without warranty of any kind.

Source and complete license: https://github.com/emscripten-core/emscripten

## musl libc

Copyright © 2005–2020 Rich Felker, et al.

Licensed under the MIT License. Permission is granted, free of charge, to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies, provided that the copyright and permission notice are included in all copies or substantial portions. The software is provided “as is”, without warranty of any kind.

Source and complete copyright inventory: https://musl.libc.org/

## LLVM runtime libraries

The Emscripten link may include LLVM libc++, libc++abi, compiler-rt, libunwind, or llvm-libc portions. These are licensed under the Apache License 2.0 with LLVM Exceptions. The complete Apache License 2.0 is reproduced below.

LLVM exception: if compiling source embeds portions of this software into an object form of that source, those embedded portions may be redistributed in object form without complying with Sections 4(a), 4(b), and 4(d) of the Apache License. If compiled forms are combined or linked with GPLv2 software and a court finds an Apache License section conflicts with GPLv2, the conflicting section may be waived in its entirety solely with respect to that combined software.

Source and license: https://llvm.org/
