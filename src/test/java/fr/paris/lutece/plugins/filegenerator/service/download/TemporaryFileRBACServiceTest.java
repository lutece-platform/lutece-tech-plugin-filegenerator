/*
 * Copyright (c) 2002-2022, City of Paris
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions
 * are met:
 *
 *  1. Redistributions of source code must retain the above copyright notice
 *     and the following disclaimer.
 *
 *  2. Redistributions in binary form must reproduce the above copyright notice
 *     and the following disclaimer in the documentation and/or other materials
 *     provided with the distribution.
 *
 *  3. Neither the name of 'Mairie de Paris' nor 'Lutece' nor the names of its
 *     contributors may be used to endorse or promote products derived from
 *     this software without specific prior written permission.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS"
 * AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE
 * IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE
 * ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDERS OR CONTRIBUTORS BE
 * LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR
 * CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF
 * SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS
 * INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN
 * CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE)
 * ARISING IN ANY WAY OUT OF THE USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE
 * POSSIBILITY OF SUCH DAMAGE.
 *
 * License 1.0
 */
package fr.paris.lutece.plugins.filegenerator.service.download;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import fr.paris.lutece.plugins.filegenerator.business.TemporaryFile;
import fr.paris.lutece.plugins.filegenerator.business.TemporaryFileHome;
import fr.paris.lutece.portal.business.user.AdminUser;
import fr.paris.lutece.portal.service.admin.AccessDeniedException;
import fr.paris.lutece.portal.service.file.FileService;
import fr.paris.lutece.test.LuteceTestCase;

/**
 * Access check of the temporary files: a request that does not designate a temporary file of the user is refused, never
 * answered by a server error (the provider may be configured for files that are not temporary files, which carry no
 * resource id)
 */
public class TemporaryFileRBACServiceTest extends LuteceTestCase
{
    private final TemporaryFileRBACService _service = new TemporaryFileRBACService( );
    private AdminUser _owner;
    private AdminUser _other;
    private TemporaryFile _file;

    @BeforeEach
    protected void createFile( )
    {
        _owner = new AdminUser( );
        _owner.setUserId( 1 );
        _other = new AdminUser( );
        _other.setUserId( 2 );
        _file = new TemporaryFile( );
        _file.setUser( _owner );
        TemporaryFileHome.create( _file );
    }

    @AfterEach
    protected void removeFile( )
    {
        TemporaryFileHome.remove( _file.getIdFile( ) );
    }

    private static Map<String, String> resource( String strResourceId )
    {
        Map<String, String> fileData = new HashMap<>( );
        if ( strResourceId != null )
        {
            fileData.put( FileService.PARAMETER_RESOURCE_ID, strResourceId );
        }
        return fileData;
    }

    @Test
    public void testOwnerIsAllowed( ) throws Exception
    {
        _service.checkAccessRights( resource( String.valueOf( _file.getIdFile( ) ) ), _owner );
    }

    @Test
    public void testOtherUserIsRefused( )
    {
        assertThrows( AccessDeniedException.class,
                ( ) -> _service.checkAccessRights( resource( String.valueOf( _file.getIdFile( ) ) ), _other ) );
    }

    @Test
    public void testNoUserIsRefused( )
    {
        assertThrows( AccessDeniedException.class,
                ( ) -> _service.checkAccessRights( resource( String.valueOf( _file.getIdFile( ) ) ), null ) );
    }

    @Test
    public void testMissingEmptyOrForgedResourceIdIsRefused( )
    {
        for ( String strResourceId : new String [ ] {
                null, "", "  ", "abc", "-5", "12a", "99999999999"
        } )
        {
            assertThrows( AccessDeniedException.class, ( ) -> _service.checkAccessRights( resource( strResourceId ), _owner ),
                    "resource id " + strResourceId );
        }
    }

    @Test
    public void testUnknownTemporaryFileIsRefused( )
    {
        assertThrows( AccessDeniedException.class,
                ( ) -> _service.checkAccessRights( resource( String.valueOf( _file.getIdFile( ) + 1000 ) ), _owner ) );
    }

    @Test
    public void testNoFileDataIsRefused( )
    {
        assertThrows( AccessDeniedException.class, ( ) -> _service.checkAccessRights( null, _owner ) );
    }
}
